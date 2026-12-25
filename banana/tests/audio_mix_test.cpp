#include "../native/audio_mix.hpp"
#include <cassert>
#include <array>
int main(){
    tube::AudioMix mix;
    std::array<int16_t,4> game{1000,-1000,30000,-30000}, video{500,-500,30000,-30000}, out{};
    mix.set({100,0},0);mix.mix(game.data(),video.data(),out.data(),2,2);assert(out==game);
    mix.set({0,100},0);mix.mix(game.data(),video.data(),out.data(),2,2);assert(out==video);
    mix.set({50,50},0);mix.mix(game.data(),video.data(),out.data(),2,2);assert((out==std::array<int16_t,4>{750,-750,30000,-30000}));
    mix.set({100,100},0);mix.mix(game.data(),video.data(),out.data(),2,2);assert((out==std::array<int16_t,4>{1500,-1500,32767,-32768}));
    mix.set({0,0},2);mix.mix(game.data(),video.data(),out.data(),2,2);assert(out[0]==750&&out[1]==-750&&out[2]==0&&out[3]==0);
    mix.set({0,100},0);mix.mix(nullptr,video.data(),out.data(),2,2);assert(out==video);
    mix.set({100,0},0);mix.mix(nullptr,video.data(),out.data(),2,2);assert((out==std::array<int16_t,4>{}));
}
