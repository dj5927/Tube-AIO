#include "../native/rgds_launch_policy.hpp"
#include <cassert>
#include <iostream>
int main(){
 using namespace tube;
 assert(trustedRetroarchWrapper("/usr/libexec/banana/run-retroarch picodrive %ROM%"));
 assert(trustedRetroarchWrapper("/usr/libexec/banana/run-ps1 %ROM%"));
 assert(trustedRetroarchWrapper("/usr/libexec/banana/run-pico8 %ROM%"));
 assert(!trustedRetroarchWrapper("/data/ports/run-retroarch %ROM%"));
 assert(!trustedRetroarchWrapper("/usr/libexec/banana/run-nds %ROM%"));
 RgdsLaunchFacts f{true,true,false,false,false,true};assert(eligibleGameLaunch(f));
 for(unsigned i=0;i<6;i++){auto a=f;switch(i){case 0:a.topSingleLease=false;break;case 1:a.lowerTouch=false;break;case 2:a.parental=true;break;case 3:a.actualDual=true;break;case 4:a.lowerEngineControls=true;break;case 5:a.scopedPcmCompatible=false;break;}assert(!eligibleGameLaunch(a));}
 std::cout<<"RGDS_SINGLE_PANEL_GATE_OK\n";
}
