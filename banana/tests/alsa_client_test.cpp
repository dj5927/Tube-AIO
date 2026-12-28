#include "../native/alsa_client.hpp"
#include "../native/alsa_sink.hpp"
#include <cassert>
#include <cstdio>
#include <atomic>
#include <thread>
int main(){
 using namespace tube;
 int g[2],v[2];assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,g)==0);
 assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,v)==0);
 snd_pcm_t *game=nullptr,*video=nullptr;
 assert(AlsaClient::create(&game,g[1],31)==0&&AlsaClient::create(&video,v[1],31)==0);
 auto setup=[](snd_pcm_t* p){
    int r=snd_pcm_set_params(p,SND_PCM_FORMAT_S16_LE,SND_PCM_ACCESS_RW_INTERLEAVED,2,48000,0,50000);
    if(r<0)std::fprintf(stderr,"client setup: %s\n",snd_strerror(r));
    assert(r==0&&snd_pcm_prepare(p)==0);
    assert(snd_pcm_start(p)==0);
 };
 setup(game);setup(video);
 AudioBroker broker(g[0],v[0],31);AlsaSink sink;assert(sink.open("null")==0);
 std::array<int16_t,audioPeriod*2> a{},b{},out{};a.fill(1200);b.fill(2400);
 auto period=[&](){
    assert(snd_pcm_writei(game,a.data(),audioPeriod)==audioPeriod);
    assert(snd_pcm_writei(video,b.data(),audioPeriod)==audioPeriod);
    assert(broker.drain(AudioSource::game)&&broker.drain(AudioSource::video));
    snd_pcm_sframes_t delay=-1;assert(snd_pcm_delay(game,&delay)==0&&delay==audioPeriod);
    assert(broker.prepare(out.data(),audioPeriod));
    assert(sink.write(out.data(),audioPeriod)==0&&broker.commit());
    assert(broker.credit(AudioSource::game)&&broker.credit(AudioSource::video));
    assert(snd_pcm_delay(game,&delay)==0&&delay==0);
    assert(snd_pcm_delay(video,&delay)==0&&delay==0);
    assert(snd_pcm_avail_update(game)>0&&snd_pcm_avail_update(video)>0);
 };
 auto check=[&](int gg,int vv,int expected){assert(broker.policyGain(gg,vv));period();period();period();
    assert(std::all_of(out.begin(),out.end(),[&](auto x){return x==expected;}));};
 check(100,0,1200);check(0,100,2400);check(100,100,3600);
 // Drop the running GAME stream with outstanding PCM. Keep both actual
 // ALSA handles, and ensure the video ring is not discarded by this flush.
 assert(snd_pcm_writei(game,a.data(),audioPeriod)==audioPeriod);
 assert(snd_pcm_writei(video,b.data(),audioPeriod)==audioPeriod);
 assert(broker.drain(AudioSource::game)&&broker.drain(AudioSource::video));
 assert(snd_pcm_drop(game)==0);
 std::atomic<bool> recovered{false};
 std::thread prepareAgain([&]{recovered=snd_pcm_prepare(game)==0;});
 std::this_thread::sleep_for(std::chrono::milliseconds(10));
 assert(broker.drain(AudioSource::game)&&broker.drain(AudioSource::video));
 assert(broker.prepare(out.data(),audioPeriod)&&broker.commit());
 assert(std::all_of(out.begin(),out.end(),[](auto x){return x==2400;}));
 assert(broker.credit(AudioSource::game)&&broker.credit(AudioSource::video));
 prepareAgain.join();assert(recovered&&snd_pcm_start(game)==0);
 check(100,100,3600);
 snd_pcm_drop(game);snd_pcm_close(game);snd_pcm_drop(video);snd_pcm_close(video);
 close(g[0]);close(g[1]);close(v[0]);close(v[1]);
 std::puts("TUBE_ALSA_CLIENT_IOPLUG_OK two actual ALSA playback handles -> broker -> null ALSA sink, delay and source gains");
}
