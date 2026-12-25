#include "../native/mix_bus.hpp"
#include <cassert>
#include <array>
#include <thread>
int main(){
    tube::PcmRing<4> ring;std::array<int16_t,10> a{1,2,3,4,5,6,7,8,9,10};std::array<int16_t,10> out{};
    assert(ring.push(a.data(),5)==4&&ring.dropped()==1);
    assert(ring.pull(out.data(),3)==3&&out[0]==1&&out[5]==6);
    assert(ring.push(a.data(),3)==3);
    assert(ring.pull(out.data(),5)==4&&ring.missing()==1&&(out==std::array<int16_t,10>{7,8,1,2,3,4,5,6,0,0}));
    tube::MixBus<8,2> bus;std::array<int16_t,4> game{1000,-1000,2000,-2000},video{500,-500,600,-600};std::array<int16_t,4> mixed{};
    bus.setGains({100,0});bus.writeGame(game.data(),2);bus.writeVideo(video.data(),2);bus.pump(mixed.data(),2,0);assert(mixed==game);
    bus.setGains({0,100});bus.writeGame(game.data(),2);bus.writeVideo(video.data(),2);bus.pump(mixed.data(),2,0);assert(mixed==video);
    bus.setGains({100,100});bus.writeVideo(video.data(),2);bus.pump(mixed.data(),2,0);assert(mixed==video&&bus.gameMissing()==2);
    bus.writeGame(game.data(),2);bus.writeVideo(video.data(),2);bus.pump(mixed.data(),2,0);assert((mixed==std::array<int16_t,4>{1500,-1500,2600,-2600}));
    // Actual producer/consumer threads transfer 20,000 numbered frames. Ring may
    // be full, so producer retries the same number. No data reorder or torn stereo.
    tube::PcmRing<16> concurrent;
    std::thread writer([&]{for(int i=1;i<=20000;++i){int16_t p[2]={int16_t(i),int16_t(-i)};while(!concurrent.push(p,1))std::this_thread::yield();}});
    for(int i=1;i<=20000;++i){int16_t p[2];while(!concurrent.pull(p,1))std::this_thread::yield();assert(p[0]==i&&p[1]==-i);}
    writer.join();
}
