#include "../native/native_control.hpp"
#include <cassert>
#include <cstdio>
int main(int argc,char** argv){
    using namespace tube;
    auto x=parseNativeReceipt("TUBE1 123 1 35 65\n");assert(x&&x->revision==123&&x->opened&&x->game==35&&x->video==65);
    assert(!parseNativeReceipt("TUBE1 1 2 0 0\n"));assert(!parseNativeReceipt("TUBE1 1 0 101 0\n"));
    assert(!parseNativeReceipt("TUBE1 1 0 100 0 extra\n"));assert(!parseNativeReceipt("TUBE1 -1 0 100 0\n"));
    if(argc==2){
        NativeControl wrong(argv[1],geteuid(),getpid());
        assert(!wrong.exchange(NativeOp::begin));
        NativeControl ctrl(argv[1],geteuid(),getppid());
        auto start=ctrl.exchange(NativeOp::begin);assert(start&&start->opened&&start->game==100&&start->video==100);
        auto normal=ctrl.exchange(NativeOp::state);assert(normal&&normal->opened&&normal->revision==start->revision);
        auto closed=ctrl.exchange(NativeOp::close);assert(closed&&!closed->opened&&closed->game==100&&closed->video==0);
        assert(closed->revision>start->revision);
        std::puts("TUBE_NATIVE_CONTROL_SOCKET_OK owner-only begin/state/close exact receipt");
    }else std::puts("TUBE_NATIVE_CONTROL_PARSE_OK");
}
