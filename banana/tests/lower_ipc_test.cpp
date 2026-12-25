#include "../native/lower_ipc.hpp"
#include <cassert>
#include <cstdio>
#include <sys/wait.h>
int main(){
    using namespace tube;
    LowerEndpoints e;assert(e.create(9));assert(!e.create(10));
    assert(validPeer(e.workerFd()));
    auto* m=mapExisting(e.frameFd());assert(m&&m->active(9));
    assert(ftruncate(e.frameFd(),1)==-1);
    munmap(m,sizeof(FrameMailbox));
    assert(!e.sendTouch({8,TouchKind::down,50,50}));
    assert(!e.sendTouch({9,TouchKind::down,640,50}));
    assert(!e.sendTouch({9,static_cast<TouchKind>(99),50,50}));
    assert(e.sendTouch({9,TouchKind::down,320,240}));
    TouchMessage t{};assert(readTouch(e.workerFd(),9,t)==TouchRead::event&&t.x==320);
    assert(readTouch(e.workerFd(),9,t)==TouchRead::none);
    const char bad[]="invalid";assert(send(e.ownerFd(),bad,sizeof(bad),0)==sizeof(bad));
    assert(readTouch(e.workerFd(),9,t)==TouchRead::invalid);
    assert(e.sendTouch({9,TouchKind::up,320,240}));
    assert(readTouch(e.workerFd(),9,t)==TouchRead::event&&t.kind==TouchKind::up);
    e.reset();assert(!e.sendTouch({9,TouchKind::up,320,240}));
    std::puts("TUBE_LOWER_IPC_OK sealed mapping, touch bounds, wrong-generation rejection, nonblocking transport");
}
