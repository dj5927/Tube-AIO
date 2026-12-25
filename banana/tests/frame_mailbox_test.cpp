// Real Linux cross-process MAP_SHARED test: no DRM, media, or device access.
#include "../native/frame_mailbox.hpp"
#include <algorithm>
#include <cassert>
#include <chrono>
#include <cstdio>
#include <new>
#include <thread>
#include <vector>
#include <sys/mman.h>
#include <sys/wait.h>
#include <unistd.h>
int main(){
    using namespace tube;
    auto* map=mmap(nullptr,sizeof(FrameMailbox),PROT_READ|PROT_WRITE,MAP_SHARED|MAP_ANONYMOUS,-1,0);
    assert(map!=MAP_FAILED);
    auto* box=new(map)FrameMailbox();
    std::vector<std::uint32_t> pixels(lowerPixels,0);
    std::uint64_t last=0;
    assert(!box->publish(1,pixels.data(),pixels.size()));
    assert(!box->open(0)&&box->open(7)&&!box->open(8));
    assert(!box->publish(7,pixels.data(),pixels.size()-1));
    // Fill three slots, then prove newest-frame overwrite under UI backpressure.
    for(unsigned i=1;i<=8;++i){std::fill(pixels.begin(),pixels.end(),i);assert(box->publish(7,pixels.data(),pixels.size()));}
    assert(box->readLatest(7,pixels.data(),pixels.size(),last)&&last==8);
    assert(std::all_of(pixels.begin(),pixels.end(),[](auto v){return v==8;}));
    assert(!box->readLatest(7,pixels.data(),pixels.size(),last));
    box->close();assert(!box->readLatest(7,pixels.data(),pixels.size(),last));
    assert(!box->publish(7,pixels.data(),pixels.size()));
    assert(!box->open(7));assert(box->open(9));last=0;assert(!box->readLatest(9,pixels.data(),pixels.size(),last));
    pid_t pid=fork();assert(pid>=0);
    if(pid==0){
        for(unsigned i=1;i<=200;++i){std::fill(pixels.begin(),pixels.end(),i+1000);
            while(!box->publish(9,pixels.data(),pixels.size())){if(!box->active(9))_exit(3);std::this_thread::yield();}
            std::this_thread::sleep_for(std::chrono::microseconds(100));
        }
        _exit(0);
    }
    unsigned observed=0;std::uint32_t prev=0;bool final=false;
    const auto deadline=std::chrono::steady_clock::now()+std::chrono::seconds(10);
    while(std::chrono::steady_clock::now()<deadline){
        if(box->readLatest(9,pixels.data(),pixels.size(),last)){
            const auto colour=pixels[0];assert(colour>=1001&&colour<=1200&&colour>prev);
            assert(std::all_of(pixels.begin(),pixels.end(),[&](auto v){return v==colour;}));
            prev=colour;++observed;if(colour==1200){final=true;break;}
        }
        std::this_thread::yield();
    }
    box->close();int status=0;assert(waitpid(pid,&status,0)==pid&&WIFEXITED(status)&&WEXITSTATUS(status)==0);
    assert(final&&observed>0);
    box->~FrameMailbox();munmap(map,sizeof(FrameMailbox));
    std::printf("TUBE_LOWER_MAILBOX_OK %u/200 coherent frames, newest delivered, %zu bytes\n",observed,sizeof(FrameMailbox));
}
