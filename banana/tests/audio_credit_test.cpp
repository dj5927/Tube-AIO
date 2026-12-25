#include "../native/audio_client.hpp"
#ifdef TUBE_ALSA_NULL
#include "../native/alsa_sink.hpp"
#endif
#include <cassert>
#include <cstdio>
int main(){
 using namespace tube;
 int g[2],v[2];assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,g)==0);
 assert(socketpair(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0,v)==0);
 AudioBroker b(g[0],v[0],25);AudioClient game(g[1],25),video(v[1],25);
 std::array<int16_t,audioPeriod*2> a{},c{},out{};a.fill(1000);c.fill(2000);
#ifdef TUBE_ALSA_NULL
 AlsaSink sink;assert(sink.open("null")==0);
#endif
 for(int i=0;i<16;++i){
    assert(game.write(a.data(),audioPeriod)==audioPeriod);
    assert(video.write(c.data(),audioPeriod)==audioPeriod);
    assert(b.drain(AudioSource::game)&&b.drain(AudioSource::video));
 }
 assert(game.outstanding()==3840&&video.outstanding()==3840);
 assert(!game.write(a.data(),audioPeriod)); // backpressure, no hidden drop
 assert(b.prepare(out.data(),audioPeriod));assert(!b.prepare(out.data(),audioPeriod));
 assert(b.credit(AudioSource::game)&&game.refresh()&&game.credited()==0); // not before sink accepts
#ifdef TUBE_ALSA_NULL
 assert(sink.write(out.data(),audioPeriod)==0);
#endif
 assert(b.commit()&&b.credit(AudioSource::game)&&b.credit(AudioSource::video));
 assert(game.refresh()&&video.refresh()&&game.credited()==240&&video.credited()==240);
 assert(game.write(a.data(),audioPeriod)==audioPeriod&&game.outstanding()==3840);
 assert(b.drain(AudioSource::game));
 for(int i=0;i<16;++i){
    assert(b.prepare(out.data(),audioPeriod));
#ifdef TUBE_ALSA_NULL
    assert(sink.write(out.data(),audioPeriod)==0);
#endif
    assert(b.commit()); // cumulative credit need not be emitted per block
 }
 assert(b.credit(AudioSource::game)&&b.credit(AudioSource::video));
 assert(game.refresh()&&video.refresh()&&game.outstanding()==0&&video.outstanding()==0);
 PcmCredit invalid{25,game.submitted()+1};
 assert(send(g[0],&invalid,sizeof(invalid),0)==sizeof(invalid));
 assert(!game.refresh()&&!game.good());
 close(v[0]);assert(!video.refresh()&&!video.good());
 close(g[0]);close(g[1]);close(v[1]);
 std::puts("TUBE_PCM_CREDIT_OK 3840-frame backpressure, post-sink cumulative credits, malformed and closed-peer rejection");
}
