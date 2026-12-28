// Contract against the precise RGDS Display::present/Damage API, no real device.
#include "../native/rgds_lower_adapter.hpp"
#include <cassert>
#include <cstdio>
#include <algorithm>
using namespace tube;
struct Damage{int x0=0,y0=0,x1=0,y1=0;};
struct MockBackend {
 std::array<uint32_t,lowerPixels> top{};
 int invalidations=0;
 const uint32_t* pixels(int s){assert(s==0);return top.data();}
 void invalidate(){++invalidations;}
};
struct MockDisplay {
 bool opened=true,pending=false,fail=false;int lease=0,w=640,h=480,flips=0;
 bool isOpen()const{return opened;}int leasedScreen()const{return lease;}int width()const{return w;}int height()const{return h;}bool flipPending()const{return pending;}
 bool present(const uint32_t* const scr[2],const Damage d[2]){
    assert(scr[0]&&scr[1]);assert(d[0].x0==0&&d[0].y0==0&&d[0].x1==0&&d[0].y1==0);
    assert(d[1].x0==0&&d[1].y0==0&&d[1].x1==w&&d[1].y1==h);
    assert(std::all_of(scr[1],scr[1]+static_cast<size_t>(w)*h,[](auto x){return x==0xff4157;}));++flips;return !fail;
 }
};
struct MockOwner {
 bool enabled=false,started=false,ready=false;
 void updatePolicy(LowerPolicy p){enabled=p.allowed();if(!p.owned())close();}
 bool busy()const{return started;}
 bool visible()const{return started&&enabled;}
 bool start(const WorkerProfile&){if(!enabled)return false;started=true;ready=true;return true;}
 void close(){started=false;ready=false;}
 bool read(uint32_t* data,size_t n){if(!visible()||!ready)return false;assert(n==lowerPixels);std::fill(data,data+n,0xff4157);ready=false;return true;}
 static inline int lastX=-1,lastY=-1;
 bool touch(TouchKind,int x,int y){lastX=x;lastY=y;return visible()&&x>=0&&x<640&&y>=0&&y<480;}
};
int main(){
 RgdsLowerAdapter<MockOwner> bridge;MockDisplay disp;MockBackend be;WorkerProfile p{};
 LowerPolicy facts{true,true,true,true,true,true,false,false,false};
 assert(bridge.offer(facts,disp,1));
 assert(!bridge.offer(facts,disp,0));
 disp.lease=1;assert(!bridge.offer(facts,disp,1));disp.lease=0;
 disp.w=1024;assert(!bridge.offer(facts,disp,1));disp.w=640;
 auto dual=facts;dual.singleScreen=false;assert(!bridge.offer(dual,disp,1));
 assert(bridge.launch(p,facts,disp,1));assert(bridge.pollTimeout(100)==16);
 assert(!bridge.handleLowerTouch(TouchKind::up,100,100,0));
 disp.pending=true;
 assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::waiting&&disp.flips==0);
 assert(bridge.handleLowerTouch(TouchKind::down,100,100,1)); // no game tile or browser touch before visible frame
 disp.pending=false;
 assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::presented&&disp.flips==1);
 assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::presented&&disp.flips==1);
 assert(bridge.handleLowerTouch(TouchKind::down,100,100,1));
 auto menu=facts;menu.menuOpen=true;
 assert(bridge.tick<Damage>(menu,disp,be,1)==LowerPresent::restore&&be.invalidations==1);
 assert(bridge.tick<Damage>(menu,disp,be,1)==LowerPresent::normal&&disp.flips==1);
 assert(!bridge.handleLowerTouch(TouchKind::up,100,100,1));assert(bridge.pollTimeout(100)==100);
 assert(!bridge.offer(facts,disp,1));assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::presented&&disp.flips==2);
 bridge.appRequestedClose();assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::restore&&be.invalidations==2);
 assert(bridge.launch(p,facts,disp,1));disp.fail=true;assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::restore&&be.invalidations==3);
 disp.fail=false;disp.w=1024;disp.h=768;
 assert(bridge.offer(facts,disp,1));assert(bridge.launch(p,facts,disp,1));
 assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::presented);
 assert(bridge.handleLowerTouch(TouchKind::down,160,160,1));assert(MockOwner::lastX==100&&MockOwner::lastY==100);
 bridge.close();assert(bridge.tick<Damage>(facts,disp,be,1)==LowerPresent::restore);
 std::puts("TUBE_RGDS_UI_ADAPTER_OK upper damage empty, lower full, touch scope, menu/app-close/flip-fail restore");
}
