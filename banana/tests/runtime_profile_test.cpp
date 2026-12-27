// Pure receipt/awake parsing, no runtime provisioning or device changes.
#include "../native/rgds_runtime_profile.hpp"
#include <cassert>
#include <cstdio>
using namespace tube;
int main(){
    auto id=parseRuntimeReceipt("TUBE1 42 254 0\n");
    assert(id&&id->id==42&&id->major==254&&id->minor==0);
    for(const auto* text:{"TUBE1 0 254 0","TUBE1 42 254 0 extra","TUBE1 -1 3 4","TUBE1 42 9999999999999 0","BAD 42 1 2"})
        assert(!parseRuntimeReceipt(text));
    assert(fdinfoMountId("pos:\t0\nflags:\t0100000\nmnt_id:\t42\nino:\t2\n")==42);
    assert(!fdinfoMountId("mnt_id:\t42\nmnt_id:\t43\n"));
    assert(!fdinfoMountId("mnt_id:\t0\n"));
    assert(!fdinfoMountId("mnt_id:\t42 extra\n"));
    assert(parseAwake("2.000 0.000\n"));
    for(const auto* text:{"","2 3","-1 0","nan 0","0 0 extra"})assert(!parseAwake(text));
    std::puts("TUBE_RUNTIME_PROFILE_CONTRACT_OK exact receipt and lid/suspend state");
}
