// Actual libasound plug-in discovery via a private temporary config.
// Numeric fixture only; all output goes to ALSA null (no sound).
#include "../native/audio_broker.hpp"
#include "../native/alsa_sink.hpp"
#include <cassert>
#include <cstdio>
#include <fstream>
#include <string>
#include <sys/stat.h>
#include <sys/un.h>
int listenSocket(const std::string& path){
 int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC,0);assert(fd>=0);
 sockaddr_un a{};a.sun_family=AF_UNIX;assert(path.size()<sizeof(a.sun_path));
 std::memcpy(a.sun_path,path.c_str(),path.size()+1);
 assert(bind(fd,reinterpret_cast<sockaddr*>(&a),sizeof(a))==0);
 assert(chmod(path.c_str(),0600)==0&&listen(fd,1)==0);return fd;
}
int main(int argc,char** argv){
 using namespace tube;
 assert(argc==2&&argv[1][0]=='/');
 char temp[]="/tmp/tube-module-XXXXXX";assert(mkdtemp(temp));
 std::string dir=temp,gs=dir+"/g.sock",vs=dir+"/v.sock",conf=dir+"/asound.conf";
 int gl=listenSocket(gs),vl=listenSocket(vs);
 {
  std::ofstream f(conf);
  f<<"pcm_type.tubeprivate { lib \""<<argv[1]<<"\" }\n";
  f<<"pcm.game { type tubeprivate socket \""<<gs<<"\" generation 41 }\n";
  f<<"pcm.video { type tubeprivate socket \""<<vs<<"\" generation 41 }\n";
  f<<"pcm.tube_bad { type tubeprivate socket \""<<dir<<"/absent.sock\" generation 41 }\n";
  f<<"pcm.null { type null }\n";
 }
 assert(setenv("ALSA_CONFIG_PATH",conf.c_str(),1)==0);
 snd_pcm_t *game=nullptr,*video=nullptr,*bad=nullptr;
 assert(snd_pcm_open(&bad,"tube_bad",SND_PCM_STREAM_PLAYBACK,SND_PCM_NONBLOCK)<0);
 assert(snd_pcm_open(&game,"game",SND_PCM_STREAM_PLAYBACK,SND_PCM_NONBLOCK)==0);
 assert(snd_pcm_open(&video,"video",SND_PCM_STREAM_PLAYBACK,SND_PCM_NONBLOCK)==0);
 int g=accept4(gl,nullptr,nullptr,SOCK_CLOEXEC|SOCK_NONBLOCK),v=accept4(vl,nullptr,nullptr,SOCK_CLOEXEC|SOCK_NONBLOCK);
 assert(g>=0&&v>=0);
 auto setup=[](snd_pcm_t* p){assert(snd_pcm_set_params(p,SND_PCM_FORMAT_S16_LE,SND_PCM_ACCESS_RW_INTERLEAVED,2,48000,0,50000)==0);assert(snd_pcm_prepare(p)==0&&snd_pcm_start(p)==0);};
 setup(game);setup(video);
 AudioBroker broker(g,v,41);AlsaSink sink;assert(sink.open("null")==0);
 std::array<int16_t,audioPeriod*2> a{},b{},out{};a.fill(1300);b.fill(2700);
 auto period=[&](){
    assert(snd_pcm_writei(game,a.data(),audioPeriod)==audioPeriod&&snd_pcm_writei(video,b.data(),audioPeriod)==audioPeriod);
    assert(broker.drain(AudioSource::game)&&broker.drain(AudioSource::video));
    assert(broker.prepare(out.data(),audioPeriod)&&sink.write(out.data(),audioPeriod)==0&&broker.commit());
    assert(broker.credit(AudioSource::game)&&broker.credit(AudioSource::video));
    snd_pcm_sframes_t delay=-1;assert(snd_pcm_delay(game,&delay)==0&&delay==0&&snd_pcm_delay(video,&delay)==0&&delay==0);
    assert(snd_pcm_avail_update(game)>0&&snd_pcm_avail_update(video)>0);
 };
 for(auto [gg,vv,expected]:{std::array<int,3>{100,0,1300},{0,100,2700},{100,100,4000}}){
    assert(broker.policyGain(gg,vv));period();period();period();
    assert(std::all_of(out.begin(),out.end(),[&](auto i){return i==expected;}));
 }
 snd_pcm_drop(game);snd_pcm_close(game);snd_pcm_drop(video);snd_pcm_close(video);sink.close();
 close(g);close(v);close(gl);close(vl);unlink(gs.c_str());unlink(vs.c_str());unlink(conf.c_str());rmdir(dir.c_str());
 std::puts("TUBE_ALSA_EXTERNAL_MODULE_OK dynamic ALSA module, scoped config, two private local sockets, independent gains");
}
