#include "../native/wpe_audio_scope.hpp"
#include <cassert>
#include <cstdio>
int main(int argc,char** argv){
    using tube::videoAudioSandboxPath;
    assert(argc==2&&geteuid()!=0&&getegid()!=0);
    std::string runtime=argv[1],config=runtime+"/tube-video.conf";
    auto socket=videoAudioSandboxPath(runtime,config,geteuid(),getegid());
    assert(socket&&*socket==runtime.substr(0,runtime.size()-4)+"/video/video.sock");
    assert(!videoAudioSandboxPath(runtime,config,0,getegid()));
    assert(!videoAudioSandboxPath(runtime,config,geteuid(),getegid()+1));
    assert(!videoAudioSandboxPath(runtime,"/etc/asound.conf",geteuid(),getegid()));
    assert(!videoAudioSandboxPath(runtime+"/..",config,geteuid(),getegid()));
    assert(!videoAudioSandboxPath("/run/banana/tube-session-abcdef/game",config,geteuid(),getegid()));
    std::puts("TUBE_WPE_AUDIO_SCOPE_OK nonroot exact private socket; alternate paths denied");
}
