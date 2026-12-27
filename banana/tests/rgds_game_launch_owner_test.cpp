#include "../native/rgds_game_launch_owner.hpp"
#include <cassert>
#include <cstdio>
#include <sys/wait.h>
using namespace tube;
struct NullSink{
    int open(const std::string& route){return route=="null"?0:-1;}
    int write(const int16_t*,size_t n){return n==audioPeriod?0:-1;}
    void close(){}
};
struct FixtureHost {
    bool running=false;std::string path;
    bool start(const PreviewHostProfile& p){running=true;path=p.runtime+"/control.sock";return true;}
    bool ready(){return running;}
    const std::string& controlPath()const{return path;}
    pid_t pid()const{return 12345;}
    void stop(){running=false;}
};
static void scenario(bool available,bool routeOK){
    char tmp[]="/tmp/tube-launch-owner-XXXXXX";assert(mkdtemp(tmp));
    const std::string dir=tmp,config=dir+"/tube-game.conf";
    RgdsGameLaunchProfile p;
    p.game={dir+"/game",geteuid(),getegid()};p.video={dir+"/video",geteuid(),getegid()};
    p.gameDir=dir;p.route=routeOK?"null":"invalid";
    p.gameGeneration=11;p.firstVideoGeneration=22;
    p.worker={"/fixture",dir,dir,geteuid(),getegid()};
    p.runtimeReady=[&]{return available;};p.awake=[](){return true;};
    RgdsGameLaunchOwner<NullSink,FixtureHost> owner(std::move(p));
    assert(owner.beforeFork()==available);assert(!owner.binding());
    assert(!getenv("ALSA_CONFIG_PATH"));
    pid_t pid=fork();assert(pid>=0);
    if(pid==0){
        auto mode=owner.childAfterFork(1000);
        if(mode==GameLaunch::scoped){
            auto* value=getenv("ALSA_CONFIG_PATH");
            if(!value||config!=value||access(value,R_OK)!=0)_exit(20);
        }else if(getenv("ALSA_CONFIG_PATH"))_exit(21);
        _exit(static_cast<int>(mode));
    }
    const auto mode=owner.parentAfterFork();
    const auto expected=available&&routeOK?GameLaunch::scoped:GameLaunch::original;
    assert(mode==expected);assert(!getenv("ALSA_CONFIG_PATH"));
    assert((owner.binding()!=nullptr)==(expected==GameLaunch::scoped));
    int status=0;assert(waitpid(pid,&status,0)==pid&&WIFEXITED(status));
    assert(WEXITSTATUS(status)==static_cast<int>(expected));
    owner.finish();assert(!owner.binding());assert(access(config.c_str(),F_OK)!=0);
    assert(rmdir(dir.c_str())==0);
}
int main(){
    unsetenv("ALSA_CONFIG_PATH"); // isolated fixture process only
    scenario(false,true);scenario(true,false);scenario(true,true);
    std::puts("TUBE_RGDS_GAME_LAUNCH_OWNER_OK child-only ALSA, parent lifetime and cleanup");
}
