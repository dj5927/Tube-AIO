#include "../native/lower_owner.hpp"
#include <cassert>
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <thread>
#include <limits.h>
#include <sys/stat.h>
#include <pwd.h>
int main(int argc,char** argv){
    using namespace tube;
    if(argc==3&&std::string(argv[1])=="--rgds-lower-offscreen"){
        const auto gen=std::stoull(argv[2]);auto* b=mapExisting(lowerFrameFd);
        if(!b||!validPeer(lowerTouchFd)||!b->active(gen)||geteuid()==0)return 2;
        assert(!getenv("WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS"));
        assert(!getenv("BANANA_DRM_LEASE_FD"));
        assert(fcntl(100,F_GETFD)<0);
        std::string expected=std::string(getenv("XDG_RUNTIME_DIR"))+"/tube-video.conf";struct stat scope{};
        const char* cfg=getenv("ALSA_CONFIG_PATH");if(lstat(expected.c_str(),&scope)==0)assert(cfg&&std::string(cfg)==expected);else assert(!cfg);
        std::vector<std::uint32_t> px(lowerPixels,77);
        if(!b->publish(gen,px.data(),px.size()))return 3;
        for(;;){
            if(!b->active(gen))return 0;
            TouchMessage t{};auto r=readTouch(lowerTouchFd,gen,t);
            if(r==TouchRead::closed)return 0;
            if(r==TouchRead::invalid)return 4;
            if(r==TouchRead::event&&t.kind==TouchKind::up){std::fill(px.begin(),px.end(),99);b->publish(gen,px.data(),px.size());}
            std::this_thread::sleep_for(std::chrono::milliseconds(3));
        }
    }
    const bool root=geteuid()==0;uid_t uid=geteuid();gid_t gid=getegid();
    if(root){auto* pw=getpwnam("tubeqa");assert(pw&&pw->pw_uid&&pw->pw_gid);uid=pw->pw_uid;gid=pw->pw_gid;}
    char path[PATH_MAX];ssize_t n=readlink("/proc/self/exe",path,sizeof(path)-1);assert(n>0);path[n]=0;
    char home[]="/tmp/tube-owner-XXXXXX";assert(mkdtemp(home));if(root)assert(chown(home,uid,gid)==0);
    int fd=open("/dev/null",O_RDONLY);assert(fd>=0&&dup2(fd,100)==100);close(fd);
    setenv("BANANA_DRM_LEASE_FD","100",1);setenv("WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS","1",1);setenv("ALSA_CONFIG_PATH","/etc/asound.conf",1);
    WorkerProfile p{path,home,home,uid,gid};
    LowerPolicy allowed{true,true,true,true,true,true,false,false,false};
    LowerOwner owner;assert(!owner.start(p));
    auto bad=allowed;bad.singleScreen=false;owner.updatePolicy(bad);assert(!owner.start(p));
    owner.updatePolicy(allowed);assert(owner.start(p)&&owner.visible());
    std::vector<std::uint32_t> px(lowerPixels);
    auto waitColour=[&](std::uint32_t v){for(int i=0;i<1000;++i){if(owner.read(px.data(),px.size())&&px[0]==v)return true;std::this_thread::sleep_for(std::chrono::milliseconds(3));}return false;};
    assert(waitColour(77));assert(owner.touch(TouchKind::down,320,240)&&owner.touch(TouchKind::up,320,240));assert(waitColour(99));
    bad=allowed;bad.menuOpen=true;owner.updatePolicy(bad);assert(!owner.visible()&&!owner.read(px.data(),px.size())&&!owner.touch(TouchKind::up,320,240));
    for(int i=0;i<20;++i){owner.updatePolicy(bad);std::this_thread::sleep_for(std::chrono::milliseconds(3));}
    assert(owner.busy());owner.updatePolicy(allowed);assert(owner.visible());
    // No creation of another worker/session on menu exit.
    assert(!owner.start(p));assert(owner.touch(TouchKind::up,320,240)&&waitColour(99));
    owner.close();for(int i=0;i<300&&owner.busy();++i){owner.updatePolicy(allowed);std::this_thread::sleep_for(std::chrono::milliseconds(3));}
    assert(!owner.busy());
    p.audioConfig="/etc/asound.conf";assert(!owner.start(p));
    p.audioConfig=std::string(home)+"/tube-video.conf";
    assert(symlink("/dev/null",p.audioConfig.c_str())==0);assert(!owner.start(p));assert(unlink(p.audioConfig.c_str())==0);
    int cfg=open(p.audioConfig.c_str(),O_WRONLY|O_CREAT|O_EXCL,0600);assert(cfg>=0);
    if(root)assert(fchown(cfg,uid,gid)==0);
    close(cfg);
    assert(owner.start(p));assert(waitColour(77));
    bad=allowed;bad.awake=false;owner.updatePolicy(bad);assert(!owner.visible());
    for(int i=0;i<300&&owner.busy();++i){owner.updatePolicy(bad);std::this_thread::sleep_for(std::chrono::milliseconds(3));}
    assert(!owner.busy());close(100);assert(unlink(p.audioConfig.c_str())==0);rmdir(home);
    std::printf("TUBE_LOWER_OWNER_OK %s explicit launch, real exec, fd/env isolation, touch, F menu and sleep teardown\n",root?"root-to-nonroot":"nonroot");
}
