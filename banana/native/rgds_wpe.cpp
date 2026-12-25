// RG DS standalone screen host, first integration candidate. GPL-3.0-only.
// The WPE FDO SHM presentation technique is based on BananaBrowser's MIT-licensed
// source API usage (Copyright 2026 Anderson Leonardo / belzerra). No app logic copied.
#include <SDL.h>
#include <wpe/webkit.h>
#include <wpe/fdo.h>
#include <wpe/unstable/fdo-shm.h>
#include <wayland-server.h>
#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>
#include <chrono>
#include <thread>
#include <unistd.h>
#include <sys/mman.h>
#include <sys/wait.h>
#include <signal.h>
#include <new>
#include "frame_mailbox.hpp"

namespace {
struct Panel {
    SDL_Window* window = nullptr;
    SDL_Renderer* renderer = nullptr;
    SDL_Texture* texture = nullptr;
    wpe_view_backend_exportable_fdo* exporter = nullptr;
    wpe_view_backend* backend = nullptr;
    WebKitWebView* view = nullptr;
    int w=640,h=480;
    uint32_t id=0;
    bool dirty=false, frame_pending=false, failed=false;
    unsigned frames=0;
    std::vector<uint32_t> pixels;
    ~Panel(){
        if(view)g_object_unref(view);
        else if(exporter)wpe_view_backend_exportable_fdo_destroy(exporter);
        if(texture)SDL_DestroyTexture(texture);
        if(renderer)SDL_DestroyRenderer(renderer);
        if(window)SDL_DestroyWindow(window);
    }
    Panel(const Panel&)=delete; Panel& operator=(const Panel&)=delete;
    Panel()=default;
};
void exportShm(void* context,wpe_fdo_shm_exported_buffer* buffer){
    auto& p=*static_cast<Panel*>(context);
    auto* shm=wpe_fdo_shm_exported_buffer_get_shm_buffer(buffer);
    if(shm){
        wl_shm_buffer_begin_access(shm);
        const auto* bytes=static_cast<const uint8_t*>(wl_shm_buffer_get_data(shm));
        int w=wl_shm_buffer_get_width(shm), h=wl_shm_buffer_get_height(shm), stride=wl_shm_buffer_get_stride(shm);
        auto format=wl_shm_buffer_get_format(shm);
        if(bytes && w==p.w && h==p.h && stride>=w*4 && (format==WL_SHM_FORMAT_ARGB8888||format==WL_SHM_FORMAT_XRGB8888)){
            for(int y=0;y<h;++y)std::memcpy(p.pixels.data()+size_t(y)*w,bytes+size_t(y)*stride,size_t(w)*4);
            p.dirty=true;++p.frames;
        }else p.failed=true;
        wl_shm_buffer_end_access(shm);
    }else p.failed=true;
    wpe_view_backend_exportable_fdo_dispatch_release_shm_exported_buffer(p.exporter,buffer);
    p.frame_pending=true;
}
const wpe_view_backend_exportable_fdo_client client{nullptr,nullptr,exportShm,nullptr,nullptr};

bool createView(Panel& p){
    p.pixels.resize(size_t(p.w)*p.h);
    p.exporter=wpe_view_backend_exportable_fdo_create(&client,&p,p.w,p.h);
    if(!p.exporter)return false;
    p.backend=wpe_view_backend_exportable_fdo_get_view_backend(p.exporter);
    if(!p.backend)return false;
    wpe_view_backend_dispatch_set_size(p.backend,p.w,p.h);
    auto* wk=webkit_web_view_backend_new(p.backend,reinterpret_cast<GDestroyNotify>(wpe_view_backend_exportable_fdo_destroy),p.exporter);
    if(!wk)return false;
    p.view=WEBKIT_WEB_VIEW(g_object_new(WEBKIT_TYPE_WEB_VIEW,"backend",wk,nullptr));
    if(!p.view)return false;
    wpe_view_backend_add_activity_state(p.backend,wpe_view_activity_state_visible|wpe_view_activity_state_in_window|wpe_view_activity_state_focused);
    return true;
}
bool createPanel(Panel& p,int display,const char* title){
    SDL_Rect b{};if(SDL_GetDisplayBounds(display,&b)!=0||b.w!=640||b.h!=480){
        std::fprintf(stderr,"RG DS host requires the expected two 640x480 logical panels\n");return false;
    }
    p.window=SDL_CreateWindow(title,SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),p.w,p.h,SDL_WINDOW_FULLSCREEN_DESKTOP);
    if(!p.window)return false;
    p.id=SDL_GetWindowID(p.window);
    p.renderer=SDL_CreateRenderer(p.window,-1,SDL_RENDERER_ACCELERATED);
    if(!p.renderer)p.renderer=SDL_CreateRenderer(p.window,-1,SDL_RENDERER_SOFTWARE);
    if(!p.renderer)return false;
    p.texture=SDL_CreateTexture(p.renderer,SDL_PIXELFORMAT_ARGB8888,SDL_TEXTUREACCESS_STREAMING,p.w,p.h);
    if(!p.texture)return false;
    SDL_SetTextureBlendMode(p.texture,SDL_BLENDMODE_NONE);
    return createView(p);
}
void present(Panel& p){
    if(p.dirty && p.renderer){
        if(SDL_UpdateTexture(p.texture,nullptr,p.pixels.data(),p.w*4)!=0||SDL_RenderClear(p.renderer)!=0||SDL_RenderCopy(p.renderer,p.texture,nullptr,nullptr)!=0){p.failed=true;return;}
        SDL_RenderPresent(p.renderer);
    }
    p.dirty=false;
    if(p.frame_pending){wpe_view_backend_exportable_fdo_dispatch_frame_complete(p.exporter);p.frame_pending=false;}
}
void pointer(Panel& p,int x,int y,int kind){
    if(!p.backend)return;
    wpe_input_pointer_event e{};e.time=SDL_GetTicks();e.x=std::clamp(x,0,p.w-1);e.y=std::clamp(y,0,p.h-1);
    if(kind==0)e.type=wpe_input_pointer_event_type_motion;
    else{e.type=wpe_input_pointer_event_type_button;e.button=1;e.state=kind==1?1:0;}
    wpe_view_backend_dispatch_pointer_event(p.backend,&e);
}
void pump(){for(int i=0;i<32&&g_main_context_iteration(nullptr,FALSE);++i){}}
int selftest(){
    Panel p;p.w=160;p.h=120;
    if(!createView(p)){std::fprintf(stderr,"headless view creation failed\n");return 2;}
    webkit_web_view_load_html(p.view,"<!doctype html><html><body style='background:#ff4157'>Tube AIO SHM self-test</body></html>","http://127.0.0.1/");
    auto deadline=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    while(std::chrono::steady_clock::now()<deadline){
        pump();present(p);if(p.failed)return 3;
        if(p.frames){
            const auto pink=std::count_if(p.pixels.begin(),p.pixels.end(),[](uint32_t px){
                return ((px>>16)&255)>240 && ((px>>8)&255)>=55 && ((px>>8)&255)<=80 && (px&255)>=70 && (px&255)<=100;
            });
            if(static_cast<size_t>(pink)>p.pixels.size()/2){
                std::printf("TUBE_RGDS_HEADLESS_FRAME_OK %u %dx%d pink=%zu\n",p.frames,p.w,p.h,static_cast<size_t>(pink));return 0;
            }
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    std::fprintf(stderr,"no matching WPE SHM HTML frame; frames=%u\n",p.frames);return 4;
}
// Fixed local, silent, generated test fixture only. Test output must include
// two distinct decoded frame colours, never merely a loaded HTML page.
int selftestVideo(){
    Panel p;p.w=160;p.h=120;
    if(!createView(p))return 2;
    webkit_settings_set_media_playback_requires_user_gesture(webkit_web_view_get_settings(p.view),FALSE);
    webkit_web_view_load_uri(p.view,"file:///work/banana/ci/silent-fixture.html");
    bool redSeen=false;unsigned firstRed=0;auto deadline=std::chrono::steady_clock::now()+std::chrono::seconds(40);
    while(std::chrono::steady_clock::now()<deadline){
        pump();present(p);if(p.failed)return 3;
        auto red=std::count_if(p.pixels.begin(),p.pixels.end(),[](uint32_t px){return ((px>>16)&255)>160&&((px>>8)&255)<65&&(px&255)<65;});
        auto blue=std::count_if(p.pixels.begin(),p.pixels.end(),[](uint32_t px){return (px&255)>160&&((px>>8)&255)<65&&((px>>16)&255)<65;});
        if(!redSeen&&static_cast<size_t>(red)>p.pixels.size()/2){redSeen=true;firstRed=p.frames;}
        if(redSeen&&p.frames>firstRed&&static_cast<size_t>(blue)>p.pixels.size()/2){
            std::printf("TUBE_RGDS_SILENT_VIDEO_FRAME_OK redFrame=%u blueFrame=%u bluePixels=%zu\n",firstRed,p.frames,static_cast<size_t>(blue));return 0;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    std::fprintf(stderr,"silent local video did not advance: red=%d frames=%u\n",redSeen,p.frames);return 6;
}
// Real WPE lower-only output into a private inherited shared mapping. A
// simulated BananaUI owner consumes the pixels; neither process opens DRM.
int selftestLowerMailbox(){
    using namespace tube;
    void* map=mmap(nullptr,sizeof(FrameMailbox),PROT_READ|PROT_WRITE,MAP_SHARED|MAP_ANONYMOUS,-1,0);
    if(map==MAP_FAILED)return 2;
    auto* box=new(map)FrameMailbox();
    if(!box->open(1))return 2;
    pid_t child=fork();
    if(child<0)return 2;
    if(child==0){
        wpe_loader_init("libWPEBackend-fdo-1.0.so.1");wpe_fdo_initialize_shm();
        Panel p;p.w=lowerWidth;p.h=lowerHeight;
        if(!createView(p))_exit(3);
        webkit_web_view_load_html(p.view,"<!doctype html><html><body style='margin:0;background:#ff4157'></body></html>","http://127.0.0.1/");
        auto end=std::chrono::steady_clock::now()+std::chrono::seconds(30);
        while(box->active(1)&&std::chrono::steady_clock::now()<end){
            pump();
            if(p.failed)_exit(4);
            if(p.dirty)box->publish(1,p.pixels.data(),p.pixels.size());
            present(p);
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
        }
        _exit(0);
    }
    std::vector<std::uint32_t> pixels(lowerPixels);std::uint64_t last=0;bool ok=false;
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    while(std::chrono::steady_clock::now()<end){
        if(box->readLatest(1,pixels.data(),pixels.size(),last)){
            const auto pink=std::count_if(pixels.begin(),pixels.end(),[](uint32_t px){return ((px>>16)&255)>240&&((px>>8)&255)>=55&&((px>>8)&255)<=80&&(px&255)>=70&&(px&255)<=100;});
            if(static_cast<size_t>(pink)>pixels.size()/2){ok=true;std::printf("TUBE_WPE_LOWER_MAILBOX_OK 640x480 seq=%llu pixels=%zu\n",static_cast<unsigned long long>(last),static_cast<size_t>(pink));break;}
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    box->close();
    int status=0;pid_t waited=0;
    auto stop=std::chrono::steady_clock::now()+std::chrono::seconds(3);
    while((waited=waitpid(child,&status,WNOHANG))==0&&std::chrono::steady_clock::now()<stop)std::this_thread::sleep_for(std::chrono::milliseconds(10));
    if(waited==0){kill(child,SIGKILL);waitpid(child,&status,0);ok=false;}
    box->~FrameMailbox();munmap(map,sizeof(FrameMailbox));
    return ok&&waited==child&&WIFEXITED(status)&&WEXITSTATUS(status)==0?0:7;
}
}
int main(int argc,char** argv){
    bool videoTest=argc==2&&std::string(argv[1])=="--self-test-video";
    bool lowerTest=argc==2&&std::string(argv[1])=="--self-test-lower-mailbox";
    bool test=lowerTest||videoTest||(argc==2&&std::string(argv[1])=="--self-test");
    // Deliberately refuse an in-game window launch: lower ownership requires a
    // future BananaUI lease/compositor adapter, not a second DRM master.
    if(!test&&(argc!=2||std::string(argv[1])!="--rgds-standalone")){std::fprintf(stderr,"Use --rgds-standalone or --self-test (local fixture: --self-test-video)\n");return 2;}
    if(!test && (geteuid()==0||std::getenv("WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS"))){
        std::fprintf(stderr,"Refusing standalone browsing as root or with WebKit sandbox override\n");return 2;
    }
    if(lowerTest)return selftestLowerMailbox();
    wpe_loader_init("libWPEBackend-fdo-1.0.so.1");wpe_fdo_initialize_shm();
    if(test)return videoTest?selftestVideo():selftest();
    SDL_SetHint(SDL_HINT_TOUCH_MOUSE_EVENTS,"0");SDL_SetHint(SDL_HINT_MOUSE_TOUCH_EVENTS,"0");
    if(SDL_Init(SDL_INIT_VIDEO|SDL_INIT_EVENTS)!=0){std::fprintf(stderr,"SDL init: %s\n",SDL_GetError());return 3;}
    int status=0;
    {
        Panel top,bottom;
        if(SDL_GetNumVideoDisplays()!=2 || !createPanel(top,0,"Tube-AIO top") || !createPanel(bottom,1,"Tube-AIO lower")){
            std::fprintf(stderr,"standalone dual panel creation failed\n");status=4;
        }else{
            webkit_web_view_load_uri(top.view,"http://127.0.0.1:8765/?panel=top");
            webkit_web_view_load_uri(bottom.view,"http://127.0.0.1:8765/?panel=lower");
            bool running=true;
            while(running&&!top.failed&&!bottom.failed){
                pump();SDL_Event e;
                while(SDL_PollEvent(&e)){
                    if(e.type==SDL_QUIT||(e.type==SDL_KEYDOWN&&e.key.keysym.sym==SDLK_ESCAPE)){running=false;break;}
                    if(e.type==SDL_MOUSEMOTION||e.type==SDL_MOUSEBUTTONDOWN||e.type==SDL_MOUSEBUTTONUP){uint32_t id=e.type==SDL_MOUSEMOTION?e.motion.windowID:e.button.windowID;Panel* p=id==top.id?&top:(id==bottom.id?&bottom:nullptr);if(!p)continue;if(e.type==SDL_MOUSEMOTION)pointer(*p,e.motion.x,e.motion.y,0);else if(e.button.button==SDL_BUTTON_LEFT)pointer(*p,e.button.x,e.button.y,e.type==SDL_MOUSEBUTTONDOWN?1:2);}
                    if(e.type==SDL_FINGERDOWN||e.type==SDL_FINGERMOTION||e.type==SDL_FINGERUP){Panel* p=e.tfinger.windowID==top.id?&top:(e.tfinger.windowID==bottom.id?&bottom:nullptr);if(!p)continue;pointer(*p,int(e.tfinger.x*p->w),int(e.tfinger.y*p->h),e.type==SDL_FINGERDOWN?1:(e.type==SDL_FINGERUP?2:0));}
                }
                present(top);present(bottom);SDL_Delay(4);
            }
            if(top.failed||bottom.failed)status=5;
        }
    }
    SDL_Quit();return status;
}
