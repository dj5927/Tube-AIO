#include "../native/frame_pacer.hpp"
#include <cassert>
#include <cstdio>
using namespace std::chrono_literals;
int main() {
    tube::FramePacer paced(33ms), normal;
    const auto t = tube::FramePacer::Clock::time_point{};
    assert(paced.complete(t));
    assert(!paced.complete(t+16ms));
    assert(!paced.complete(t+32ms));
    assert(paced.complete(t+33ms));
    assert(!paced.complete(t+50ms));
    assert(paced.complete(t+66ms));
    // An idle gap never prevents the next (including final static) frame.
    assert(paced.complete(t+500ms));
    assert(normal.complete(t) && normal.complete(t+1ms));
    std::puts("TUBE_FRAME_PACER_OK");
}
