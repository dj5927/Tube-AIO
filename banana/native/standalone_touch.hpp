#pragma once
// RG DS KMSDRM uses SDL's evdev backend. Finger events have windowID=0;
// SDL 2.32.10 identifies the touchscreen by its own open evdev fd.
#include <algorithm>
#include <cmath>
#include <climits>
#include <cstdio>
#include <cstdlib>
#include <cstdint>
#include <string_view>
#include <sys/stat.h>
#include <sys/sysmacros.h>
#include <unistd.h>
#include "lower_ipc.hpp"

namespace tube {
inline int panelForTouchPath(std::string_view path,bool dsi2First) noexcept {
    // Verified RG DS DTBs: DSI-2 upper GT911 on I2C3, DSI-1 lower
    // GT911 on I2C5. Plus has only the lower touch controller. The
    // upper panel's inversion is already handled by the kernel DT.
    #ifdef TUBE_DUOLITE
    (void)dsi2First;
    const bool upper=path.find("/4a88000.i2c/")!=std::string_view::npos;
    const bool lower=path.find("/4c80000.i2c/")!=std::string_view::npos;
    if(upper==lower)return -1;
    return upper?0:1;
#else
    const bool upper=path.find("/fe5c0000.i2c/")!=std::string_view::npos;
    const bool lower=path.find("/fe5e0000.i2c/")!=std::string_view::npos;
    if(upper==lower)return -1;
    return (upper==dsi2First)?0:1;
#endif
}
inline int panelForEvdevTouch(std::int64_t touchId,bool dsi2First) noexcept {
    if(touchId<0||touchId>INT_MAX)return -1;
    const int fd=static_cast<int>(touchId);
    struct stat original{},node{};
    if(fstat(fd,&original)||!S_ISCHR(original.st_mode)||major(original.st_rdev)!=13)return -1;
    char ref[64],path[PATH_MAX],sys[PATH_MAX],actual[PATH_MAX];
    std::snprintf(ref,sizeof(ref),"/proc/self/fd/%d",fd);
    auto len=readlink(ref,path,sizeof(path)-1);
    if(len<=0||len>=static_cast<ssize_t>(sizeof(path)-1))return -1;
    path[len]=0;
    std::string_view name(path),prefix("/dev/input/event");
    if(name.substr(0,prefix.size())!=prefix||name.size()==prefix.size()||name.size()>prefix.size()+10)return -1;
    for(char ch:name.substr(prefix.size()))if(ch<'0'||ch>'9')return -1;
    if(lstat(path,&node)||!S_ISCHR(node.st_mode)||node.st_rdev!=original.st_rdev)return -1;
    const char* event=path+sizeof("/dev/input/")-1;
    std::snprintf(sys,sizeof(sys),"/sys/class/input/%.20s/device",event);
    if(!realpath(sys,actual))return -1;
    return panelForTouchPath(actual,dsi2First);
}
inline bool touchCoordinates(float x,float y,int& px,int& py) noexcept {
    if(!std::isfinite(x)||!std::isfinite(y))return false;
    px=std::min(639,static_cast<int>(std::clamp(x,0.f,1.f)*640));
    py=std::min(479,static_cast<int>(std::clamp(y,0.f,1.f)*480));
    return true;
}
// WPE's existing private protocol exposes one pointer per panel. Preserve
// a contact across press/move/release and ignore extra fingers, not clicks.
struct TouchContact {
    bool active=false;std::int64_t device=0,finger=0;
    bool accept(TouchKind kind,std::int64_t d,std::int64_t f) noexcept {
        if(kind==TouchKind::down){if(active)return false;active=true;device=d;finger=f;return true;}
        if(!active||device!=d||finger!=f)return false;
        if(kind==TouchKind::up)active=false;
        return true;
    }
};
}
