// Real nonroot loopback preview.py entry point; no external media/network.
#define TUBE_PREVIEW_HOST_FIXTURE
#include "../native/preview_host.hpp"
#include <cassert>
#include <arpa/inet.h>
using namespace tube;
static int freePort(){
    int fd=socket(AF_INET,SOCK_STREAM|SOCK_CLOEXEC,0);assert(fd>=0);
    sockaddr_in addr{};addr.sin_family=AF_INET;addr.sin_addr.s_addr=htonl(INADDR_LOOPBACK);
    assert(bind(fd,reinterpret_cast<sockaddr*>(&addr),sizeof(addr))==0);
    socklen_t len=sizeof(addr);assert(getsockname(fd,reinterpret_cast<sockaddr*>(&addr),&len)==0);
    auto port=ntohs(addr.sin_port);close(fd);return port;
}
int main(int argc,char** argv){
    assert(argc==2&&geteuid()!=0);
    char tmp[]="/tmp/tube-preview-host-XXXXXX";assert(mkdtemp(tmp));std::string dir=tmp;
    PreviewHostProfile p{dir,dir,geteuid(),getegid()};
    PreviewHost host;
    assert(host.testStart(p,argv[1],freePort()));
    assert(host.ready());
    assert(!host.testStart(p,argv[1],freePort()));
    host.stop();
    assert(!host.ready());
    assert(access((dir+"/control.sock").c_str(),F_OK)!=0);
    assert(access((dir+"/preview.ready").c_str(),F_OK)!=0);
    assert(host.testStart(p,argv[1],freePort(),true));
    host.stop();
    assert(rmdir(dir.c_str())==0);
    std::puts("TUBE_PREVIEW_HOST_OK nonroot actual server ready, stop, restart and cleanup");
}
