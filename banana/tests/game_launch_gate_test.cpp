// Real local fork/IPC lifecycle; no device, ALSA or firmware mutation.
#include "../native/game_launch_gate.hpp"
#include "../native/scoped_audio_config.hpp"
#include "../native/audio_client.hpp"
#include <cassert>
#include <cstdio>
#include <stdexcept>
#include <sys/wait.h>
#include <thread>
using namespace tube;
static int waitChild(pid_t pid){
    int status=0;assert(waitpid(pid,&status,0)==pid);assert(WIFEXITED(status));return WEXITSTATUS(status);
}
static void scenario(bool prepareOK,bool rollbackOK,bool throws,GameLaunch expected){
    GameLaunchGate gate;assert(gate.open());
    pid_t pid=fork();assert(pid>=0);
    if(pid==0){gate.childAfterFork();_exit(static_cast<int>(gate.await(1000)));}
    gate.parentAfterFork();
    int called=0,rolled=0;
    auto result=gate.prepare([&](){++called;if(throws)throw std::runtime_error("test");return prepareOK;},
        [&](){++rolled;return rollbackOK;});
    assert(result==expected);assert(called==1);
    assert(rolled==(prepareOK&&!throws?0:1));
    assert(waitChild(pid)==static_cast<int>(expected));
}

struct NullSink{
    int open(const std::string& route){return route=="null"?0:-1;}
    int write(const int16_t*,size_t n){return n==audioPeriod?0:-1;}
    void close(){}
};
static void audioSession(bool success){
    char tmp[]="/tmp/tube-gate-audio-XXXXXX";assert(mkdtemp(tmp));std::string dir=tmp;
    const std::string config=dir+"/tube-game.conf";
    AudioEndpoint game{dir+"/game",geteuid(),getegid()},video{dir+"/video",geteuid(),getegid()};
    GameAudioSession<NullSink> audio;
    GameLaunchGate gate;assert(gate.open());
    pid_t pid=fork();assert(pid>=0);
    if(pid==0){
        gate.childAfterFork();
        auto mode=gate.await(2000);
        if(mode==GameLaunch::scoped){
            if(access(config.c_str(),R_OK)!=0)_exit(20);
            int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0);
            if(fd<0)_exit(21);
            sockaddr_un a{};a.sun_family=AF_UNIX;
            std::memcpy(a.sun_path,game.path.c_str(),game.path.size()+1);
            if(connect(fd,reinterpret_cast<sockaddr*>(&a),sizeof(a))!=0)_exit(22);
            AudioClient client(fd,71);
            std::array<int16_t,audioPeriod*2> samples{};samples.fill(1);
            if(client.write(samples.data(),audioPeriod)!=audioPeriod)_exit(23);
            auto deadline=std::chrono::steady_clock::now()+std::chrono::seconds(1);
            while(client.outstanding()){
                if(!client.refresh()||std::chrono::steady_clock::now()>deadline)_exit(24);
                std::this_thread::sleep_for(std::chrono::milliseconds(1));
            }
            close(fd);_exit(2);
        }
        if(access(config.c_str(),F_OK)==0)_exit(25);
        _exit(static_cast<int>(mode));
    }
    gate.parentAfterFork();
    auto result=gate.prepare([&](){return audio.start(game,video,dir,success?"null":"invalid",71,72)&&audio.ready()&&audio.gameConfig()==config;},
                              [&](){audio.stop();return audio.gameConfig().empty();});
    assert(result==(success?GameLaunch::scoped:GameLaunch::original));
    assert(waitChild(pid)==static_cast<int>(result));
    audio.stop();
    assert(access(config.c_str(),F_OK)<0);
    assert(access(game.path.c_str(),F_OK)<0&&access(video.path.c_str(),F_OK)<0);
    assert(rmdir(dir.c_str())==0);
}

int main(){
    audioSession(true);audioSession(false);
    GameLaunchGate disabled;
    assert(disabled.await(20)==GameLaunch::original);
    assert(disabled.prepare([](){assert(false);return false;},[](){assert(false);return false;})==GameLaunch::original);
    scenario(true,true,false,GameLaunch::scoped);
    scenario(false,true,false,GameLaunch::original);
    scenario(false,false,false,GameLaunch::abort);
    scenario(false,true,true,GameLaunch::original);
    // Parent death/cancellation and timeout are not silent original-route launches.
    for(bool timeout:{false,true}){
        GameLaunchGate g;assert(g.open());
        pid_t pid=fork();assert(pid>=0);
        if(pid==0){g.childAfterFork();_exit(static_cast<int>(g.await(50)));}
        g.parentAfterFork();
        if(!timeout)g.cancel();
        assert(waitChild(pid)==0);
        if(timeout){
            int roll=0;
            assert(g.prepare([](){return true;},[&](){++roll;return true;})==GameLaunch::abort);
            assert(roll==1);
        }
    }
    std::puts("TUBE_GAME_LAUNCH_GATE_OK real fork scoped/original/abort/timeout/rollback");
}
