#include "../native/audio_broker.hpp"
#ifdef TUBE_ALSA_NULL
#include "../native/alsa_sink.hpp"
#endif
#include <algorithm>
#include <cassert>
#include <cstdio>
int main(){
 using namespace tube;
 int g[2],v[2];assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,g)==0);
 assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,v)==0);
 AudioBroker b(g[0],v[0],9);
 std::array<int16_t,audioPeriod*2> game{},video{},out{};
 // Numeric constants only, never rendered as audible audio. ALSA 'null' is a sink.
 game.fill(1000);video.fill(2000);
#ifdef TUBE_ALSA_NULL
 AlsaSink sink;assert(sink.open("null")==0);
#endif
 auto period=[&](){
    assert(sendPcm(g[1],9,game.data(),audioPeriod));assert(sendPcm(v[1],9,video.data(),audioPeriod));
    assert(b.drain(AudioSource::game)&&b.drain(AudioSource::video));
    b.mix(out.data(),audioPeriod);
#ifdef TUBE_ALSA_NULL
    assert(sink.write(out.data(),audioPeriod)==0);
#endif
 };
 auto mode=[&](int gg,int vv,int expected){
    assert(b.policyGain(gg,vv));period();period();period();
    assert(std::all_of(out.begin(),out.end(),[&](auto value){return value==expected;}));
 };
 mode(100,0,1000);mode(0,100,2000);mode(100,100,3000);mode(50,25,1000);
 assert(!b.policyGain(-1,100));
 assert(sendPcm(v[1],8,video.data(),audioPeriod));
 assert(b.receive(AudioSource::video)==AudioReceive::invalid);
 PcmPacket corrupted{};corrupted.generation=9;corrupted.frames=99999;
 assert(send(v[1],&corrupted,sizeof(corrupted),0)==sizeof(corrupted));
 assert(b.receive(AudioSource::video)==AudioReceive::invalid);
 b.mix(out.data(),audioPeriod);
 assert(std::all_of(out.begin(),out.end(),[](auto x){return x==0;}));
 assert(b.gameMissing()>=audioPeriod&&b.videoMissing()>=audioPeriod);
 close(v[1]);assert(b.receive(AudioSource::video)==AudioReceive::closed);
 close(v[0]);close(g[0]);close(g[1]);
#ifdef TUBE_ALSA_NULL
 std::puts("TUBE_AUDIO_ALSA_NULL_OK 48kHz S16 stereo, both independent streams, game/video/both, per-source volume, no audible output");
#else
 std::puts("TUBE_AUDIO_BROKER_IPC_OK independent endpoint, gains, validation and missing-source silence");
#endif
}
