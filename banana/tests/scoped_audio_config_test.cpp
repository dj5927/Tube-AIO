#include "../native/scoped_audio_config.hpp"
#include <cassert>
#include <fstream>
#include <cstdio>
struct NullSink {
 int open(const std::string& n){return n=="null"?0:-1;}
 int write(const int16_t*,size_t){return 0;}
 void close(){}
};
int main(){
 using namespace tube;
 char home[]="/tmp/tube-config-XXXXXX";assert(mkdtemp(home));std::string dir=home;
 uid_t u=geteuid();gid_t g=getegid();
 AudioEndpoint game{dir+"/g.sock",u,g},video{dir+"/v.sock",u,g};
 GameAudioSession<NullSink> service;
 assert(service.start(game,video,dir,"null",11,21)&&service.ready());
 std::ifstream gameFile(service.gameConfig());std::string body((std::istreambuf_iterator<char>(gameFile)),{});
 assert(body.find("pcm.!default")!=std::string::npos&&body.find("generation 11")!=std::string::npos);
 WorkerProfile profile{"/fixed/test",dir,dir,u,g};
 // Test as a nonroot user in CI; game profile and video profile share a
 // fixture directory only here. Production game and worker dirs are separate.
 assert(service.beginVideo(profile));
 auto readVideo=[&]{std::ifstream f(profile.audioConfig);return std::string((std::istreambuf_iterator<char>(f)),{});};
 assert(readVideo().find("generation 21")!=std::string::npos);
 assert(!service.beginVideo(profile));service.gains({0,100});service.endVideo();
 assert(access(profile.audioConfig.c_str(),F_OK)<0);
 assert(service.beginVideo(profile)&&readVideo().find("generation 22")!=std::string::npos);
 service.endVideo();
 assert(symlink("/dev/null",profile.audioConfig.c_str())==0);
 assert(!service.beginVideo(profile));assert(unlink(profile.audioConfig.c_str())==0);
 assert(service.beginVideo(profile)&&readVideo().find("generation 24")!=std::string::npos);
 service.endVideo();
 auto gamePath=service.gameConfig();service.stop();assert(access(gamePath.c_str(),F_OK)<0);
 assert(access(game.path.c_str(),F_OK)<0&&access(video.path.c_str(),F_OK)<0);
 assert(rmdir(dir.c_str())==0);std::puts("TUBE_SCOPED_PCM_PROFILE_OK exact private file and generation lifecycle, no global config");
}
