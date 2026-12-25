// Adapter for BananaOS RG DS gamePanel/display API. GPL-3.0-only.
// No direct DRM, touch device or gamepad access. The existing RGDS UI owns all.
#pragma once
#include "lower_owner.hpp"
#include <vector>
#include <chrono>

namespace tube {
enum class LowerPresent { normal,waiting,presented,restore };
template<class Owner=LowerOwner>
class RgdsLowerAdapter {
    Owner owner_;
    std::vector<std::uint32_t> frame_;
    bool frameReady_=false,dirty_=false,shown_=false,restore_=false;
    std::chrono::steady_clock::time_point start_{};
    static constexpr auto startupLimit=std::chrono::seconds(10);
    void resetFrame(){
        restore_=restore_||shown_;
        frameReady_=false;dirty_=false;shown_=false;frame_.clear();
    }
public:
    RgdsLowerAdapter()=default;
    RgdsLowerAdapter(const RgdsLowerAdapter&)=delete;
    RgdsLowerAdapter& operator=(const RgdsLowerAdapter&)=delete;
    // Derive from the trusted existing gamePanel/UI state, not from browser
    // metadata. Exact RG DS dimensions and upper leased screen checked again.
    template<class Display>
    static LowerPolicy checked(LowerPolicy p,const Display& d,int panelScreen){
        p.topLease=p.topLease&&d.isOpen()&&d.leasedScreen()==0&&panelScreen==1;
        p.lowerTouch=p.lowerTouch&&d.width()==static_cast<int>(lowerWidth)&&d.height()==static_cast<int>(lowerHeight);
        return p;
    }
    template<class Display>
    bool offer(LowerPolicy facts,const Display& d,int panelScreen)const{
        return checked(facts,d,panelScreen).allowed()&&!owner_.busy();
    }
    template<class Display>
    bool launch(const WorkerProfile& profile,LowerPolicy facts,const Display& d,int panelScreen){
        if(!offer(facts,d,panelScreen))return false;
        owner_.updatePolicy(checked(facts,d,panelScreen));
        frame_.resize(lowerPixels);
        if(!owner_.start(profile)){frame_.clear();return false;}
        frameReady_=false;dirty_=false;shown_=false;start_=std::chrono::steady_clock::now();return true;
    }
    void close(){owner_.close();resetFrame();}
    void appRequestedClose(){close();} // web session may relinquish, never grants ownership
    bool handleLowerTouch(TouchKind kind,int x,int y,int screen){
        if(screen!=1||!frameReady_||!owner_.visible())return false;
        if(!shown_)return true; // suppress a tap during first pending flip; never send it to covered tiles
        // Invalid non-move input closes safely; do not deliver it to the game
        // tiles while they are covered by this worker.
        if(!owner_.touch(kind,x,y)&&kind!=TouchKind::move)close();
        return true;
    }
    int pollTimeout(int ordinaryMs)const{return owner_.visible()?std::min(ordinaryMs,16):ordinaryMs;}
    // Real RGDS Display::present() leaves leased screen alone. Damage for top
    // is always empty. The frame vector remains alive until UI copies it;
    // normal settings renderer is invalidated on every overlay departure.
    template<class Damage,class Display,class Backend>
    LowerPresent tick(LowerPolicy facts,Display& disp,Backend& be,int panelScreen){
        owner_.updatePolicy(checked(facts,disp,panelScreen));
        if(!owner_.visible()){
            resetFrame();
            if(restore_){restore_=false;be.invalidate();return LowerPresent::restore;}
            return LowerPresent::normal;
        }
        if(frame_.size()!=lowerPixels){close();return LowerPresent::restore;}
        if(owner_.read(frame_.data(),frame_.size())){frameReady_=true;dirty_=true;}
        if(!owner_.visible()){close();be.invalidate();restore_=false;return LowerPresent::restore;}
        if(!frameReady_){
            if(std::chrono::steady_clock::now()-start_>startupLimit){close();be.invalidate();return LowerPresent::restore;}
            return LowerPresent::waiting;
        }
        if(!dirty_||disp.flipPending())return shown_?LowerPresent::presented:LowerPresent::waiting;
        const std::uint32_t* scr[2]={be.pixels(0),frame_.data()};
        Damage dmg[2]={Damage{},Damage{0,0,static_cast<int>(lowerWidth),static_cast<int>(lowerHeight)}};
        if(!disp.present(scr,dmg)){close();be.invalidate();restore_=false;return LowerPresent::restore;}
        dirty_=false;shown_=true;return LowerPresent::presented;
    }
};
}
