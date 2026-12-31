#pragma once
// Duo Lite's upper connector is physically portrait, rotated 270 degrees.
// The WPE IPC canvas stays 640x480; only presentation and input are adapted.
#include <algorithm>
#include <cmath>
namespace tube::duolite {
struct Point { int x,y; };
struct Rect { int x,y,w,h,angle; };
inline bool upperMode(int w,int h){return (w==1080&&h==1920)||(w==1920&&h==1080);}
inline bool lowerMode(int w,int h){return w==1280&&h==960;}
inline bool portrait(int w,int h){return w<h;}
inline Rect destination(int w,int h,bool upper){
    return upper&&portrait(w,h)?Rect{(w-h)/2,(h-w)/2,h,w,270}:Rect{0,0,w,h,0};
}
inline float unit(float x){return std::clamp(x,0.f,1.f);}
inline Point pointer(float x,float y,bool rotate){
    if(rotate){float tx=1.f-y;y=x;x=tx;}
    return {std::min(639,int(unit(x)*640)),std::min(479,int(unit(y)*480))};
}
inline Point cursor(int x,int y,int w,int h,bool rotate){
    const float nx=unit((x+.5f)/640.f),ny=unit((y+.5f)/480.f);
    if(rotate)return {std::min(w-1,int(ny*w)),std::min(h-1,int((1.f-nx)*h))};
    return {std::min(w-1,int(nx*w)),std::min(h-1,int(ny*h))};
}
}