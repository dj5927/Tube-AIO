#include "../native/audio_service.hpp"
#include "../native/audio_client.hpp"
#ifdef TUBE_ALSA_NULL
#include "../native/alsa_sink.hpp"
#endif
#include <cassert>
#include <cstdio>
#include <cstdlib>
using namespace tube;
#ifndef TUBE_ALSA_NULL
struct Sink{int open(const std::string& p){return p=="null"?0:-1;}int write(const int16_t*,size_t n){return n==audioPeriod?0:-1;}void close(){}};
#else
using Sink=AlsaSink;
#endif
int connectAt(const std::string& p){
 int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0);assert(fd>=0);
 sockaddr_un a{};a.sun_family=AF_UNIX;std::memcpy(a.sun_path,p.c_str(),p.size()+1);assert(connect(fd,reinterpret_cast<sockaddr*>(&a),sizeof(a))==0);return fd;
}
int main(){
 char tmp[]="/tmp/tube-service-XXXXXX";assert(mkdtemp(tmp));std::string dir=tmp,gp=dir+"/game",vp=dir+"/video";
 AudioService<Sink> s(71,72);assert(s.start({gp,geteuid(),getegid()},{vp,geteuid(),getegid()},"null"));assert(s.tick()==AudioTick::idle);
 int g=connectAt(gp);AudioClient game(g,71);
 std::array<int16_t,audioPeriod*2> a{},v{};a.fill(1000);v.fill(2000);
 auto period=[&](AudioClient* video=nullptr){
    assert(game.write(a.data(),audioPeriod)==audioPeriod);
    if(video)assert(video->write(v.data(),audioPeriod)==audioPeriod);
    assert(s.tick()==AudioTick::playing);assert(game.refresh()&&game.outstanding()==0);
    if(video)assert(video->refresh()&&video->outstanding()==0);
 };
 auto expect=[&](int value){assert(std::all_of(s.lastBlockForTest().begin(),s.lastBlockForTest().end(),[&](auto x){return x==value;}));};
 period();period();period();expect(1000);
 assert(s.setVideoSession(72));s.setGains({0,100});period();period();period();expect(0);
 int f=connectAt(vp);AudioClient video(f,72);
 s.setGains({0,100});period(&video);period(&video);period(&video);expect(2000);
 s.setGains({100,100});period(&video);period(&video);period(&video);expect(3000);
 assert(s.setVideoSession(0));period();period();period();expect(1000);
 close(f);assert(!s.setVideoSession(72));assert(s.setVideoSession(73));f=connectAt(vp);AudioClient newer(f,73);s.setGains({50,50});period(&newer);period(&newer);period(&newer);expect(1500);
 close(f);period();period();period();expect(500);
 s.setGains({0,100});period();period();period();expect(0);
 assert(s.setVideoSession(0));period();period();period();expect(1000);
 close(g);assert(s.tick()==AudioTick::gameEnded);assert(access(gp.c_str(),F_OK)<0&&access(vp.c_str(),F_OK)<0);rmdir(dir.c_str());
 std::puts("TUBE_AUDIO_SERVICE_OK pre-game route, mute before video PCM, independent gains, video loss honors selection, panel close restores game, cleanup");
}
