#include "../native/standalone_touch.hpp"
#include <cassert>
#include <limits>
#include <cstdio>
using namespace tube;
int main(){
    const auto top="/sys/devices/platform/fe5c0000.i2c/i2c-3/3-0014/input/input5";
    const auto bottom="/sys/devices/platform/fe5e0000.i2c/i2c-5/5-0014/input/input6";
    assert(panelForTouchPath(top,true)==0&&panelForTouchPath(bottom,true)==1);
    assert(panelForTouchPath(top,false)==1&&panelForTouchPath(bottom,false)==0);
    assert(panelForTouchPath("/sys/devices/virtual/input/input2",true)==-1);
    assert(panelForTouchPath("/sys/devices/fakefe5e0000.i2c/input/input2",true)==-1);
    assert(panelForEvdevTouch(-1,true)==-1&&panelForEvdevTouch(INT64_MAX,true)==-1);
    assert(panelForEvdevTouch(0,true)==-1); // stdin is not a touchscreen in this fixture
    int x,y;assert(touchCoordinates(.25f,.75f,x,y)&&x==160&&y==360);
    assert(touchCoordinates(1.f,1.f,x,y)&&x==639&&y==479);
    assert(touchCoordinates(-1.f,2.f,x,y)&&x==0&&y==479);
    assert(!touchCoordinates(std::numeric_limits<float>::quiet_NaN(),.5f,x,y));
    TouchContact first,second;
    assert(first.accept(TouchKind::down,3,10));
    assert(!first.accept(TouchKind::down,3,11));
    assert(!first.accept(TouchKind::up,3,11));
    assert(second.accept(TouchKind::down,4,12));
    assert(first.accept(TouchKind::move,3,10)&&first.accept(TouchKind::up,3,10));
    assert(second.active&&second.accept(TouchKind::up,4,12));
    assert(!first.accept(TouchKind::move,3,10)&&first.accept(TouchKind::down,3,11));
    std::puts("TUBE_RGDS_STANDALONE_TOUCH_ROUTING_OK");
}
