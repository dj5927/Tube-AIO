#include "../native/duolite_display.hpp"
#include <cassert>
#include <iostream>
using namespace tube::duolite;
int main(){
 assert(upperMode(1080,1920)&&upperMode(1920,1080)&&lowerMode(1280,960));
 assert(!upperMode(1280,960)&&!lowerMode(1080,1920));
 auto a=destination(1080,1920,true);assert(a.x==-420&&a.y==420&&a.w==1920&&a.h==1080&&a.angle==270);
 auto b=destination(1920,1080,true);assert(b.x==0&&b.w==1920&&b.angle==0);
 auto c=destination(1280,960,false);assert(c.w==1280&&c.h==960&&c.angle==0);
 for(auto v:{Point{0,0},Point{639,479},Point{73,311},Point{402,120}}){
  auto p=cursor(v.x,v.y,1080,1920,true);
  auto q=pointer(float(p.x+.5)/1080,float(p.y+.5)/1920,true);
  assert(std::abs(v.x-q.x)<=1&&std::abs(v.y-q.y)<=1);
  p=cursor(v.x,v.y,1280,960,false);q=pointer(float(p.x+.5)/1280,float(p.y+.5)/960,false);
  assert(std::abs(v.x-q.x)<=1&&std::abs(v.y-q.y)<=1);
 }
 std::cout<<"Duo geometry, upper rotation and off-center touch roundtrip passed\n";
}