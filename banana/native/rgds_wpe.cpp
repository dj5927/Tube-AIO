// RG DS standalone screen host, first integration candidate. GPL-3.0-only.
// The WPE FDO SHM presentation technique is based on BananaBrowser's MIT-licensed
// source API usage (Copyright 2026 Anderson Leonardo / belzerra). No app logic copied.
#include <SDL.h>
#include <wpe/webkit.h>
#include <wpe/fdo.h>
#include <wpe/unstable/fdo-shm.h>
#include <wpe/unstable/fdo-dmabuf.h>
#include <gbm.h>
#include <drm_fourcc.h>
#include <fcntl.h>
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
#include "lower_ipc.hpp"
#include "frame_pacer.hpp"
#include "wpe_audio_scope.hpp"
#include <sys/syscall.h>
#include <cerrno>
#include <climits>
#include <cstdlib>

namespace {
// RG DS's Panfrost EGL implementation needs an actual GBM/DMA-BUF pool.
// Only the isolated worker opens the render node, never a KMS primary card.
// Copy the finished frame into the existing bounded owner mailbox (not zero-copy).
struct RenderDevice {
    int fd=-1;gbm_device* gbm=nullptr;
    ~RenderDevice(){if(gbm)gbm_device_destroy(gbm);if(fd>=0)close(fd);}
} renderDevice;
bool initializeRenderer(){
    if(!wpe_loader_init("libWPEBackend-fdo-1.0.so.1"))return false;
    renderDevice.fd=open("/dev/dri/renderD128",O_RDWR|O_CLOEXEC|O_NOFOLLOW);
    if(renderDevice.fd>=0){
        renderDevice.gbm=gbm_create_device(renderDevice.fd);
        if(!renderDevice.gbm||!wpe_fdo_initialize_dmabuf()){
            std::fprintf(stderr,"Tube WPE: render-only GBM/DMA-BUF initialization failed\n");return false;
        }
        std::fprintf(stderr,"Tube WPE: render-only GBM/DMA-BUF pool selected\n");return true;
    }
    std::fprintf(stderr,"Tube WPE: no accessible render node, SHM candidate (%s)\n",std::strerror(errno));
    return wpe_fdo_initialize_shm();
}
struct PoolEntry {gbm_bo* bo=nullptr;int fd=-1;};
struct Panel {
    SDL_Window* window = nullptr;
    SDL_Renderer* renderer = nullptr;
    SDL_Texture* texture = nullptr;
    wpe_view_backend_exportable_fdo* exporter = nullptr;
    wpe_view_backend_dmabuf_pool_fdo* pool = nullptr;
    wpe_view_backend* backend = nullptr;
    WebKitWebView* view = nullptr;
    int w=640,h=480,windowW=640,windowH=480;
    uint32_t id=0;
    bool dirty=false, frame_pending=false, failed=false;
    bool fullscreen=false;
    tube::FramePacer pacer;
    unsigned frames=0;
    std::vector<wpe_dmabuf_pool_entry*> entries;
    std::vector<uint32_t> pixels;
    ~Panel(){
        if(view)g_object_unref(view);
        else if(exporter)wpe_view_backend_exportable_fdo_destroy(exporter);
        else if(pool)wpe_view_backend_dmabuf_pool_fdo_destroy(pool);
        // FDO 1.16.1 may leave entries until the backing client is destroyed.
        // Never reuse these buffers between views; the process exits with the session.
        if(texture)SDL_DestroyTexture(texture);
        if(renderer)SDL_DestroyRenderer(renderer);
        if(window)SDL_DestroyWindow(window);
    }
    Panel(const Panel&)=delete; Panel& operator=(const Panel&)=delete;
    Panel()=default;
};
wpe_dmabuf_pool_entry* createPoolEntry(void* context){
    auto& p=*static_cast<Panel*>(context);
    if(p.entries.size()>=6){p.failed=true;return nullptr;}
    auto* bo=gbm_bo_create(renderDevice.gbm,p.w,p.h,GBM_FORMAT_XRGB8888,GBM_BO_USE_RENDERING|GBM_BO_USE_LINEAR);
    if(!bo){std::fprintf(stderr,"Tube WPE: GBM linear allocation failed %dx%d\n",p.w,p.h);p.failed=true;return nullptr;}
    const auto modifier=gbm_bo_get_modifier(bo);
    int fd=gbm_bo_get_fd(bo);
    const auto stride=gbm_bo_get_stride(bo);
    if(fd<0||stride<static_cast<unsigned>(p.w*4)||gbm_bo_get_plane_count(bo)!=1||
       (modifier!=DRM_FORMAT_MOD_LINEAR&&modifier!=DRM_FORMAT_MOD_INVALID)){
        if(fd>=0)close(fd);
        gbm_bo_destroy(bo);p.failed=true;return nullptr;
    }
    wpe_dmabuf_pool_entry_init init{};
    init.width=p.w;init.height=p.h;init.format=DRM_FORMAT_XRGB8888;init.num_planes=1;
    init.fds[0]=fd;init.strides[0]=stride;init.offsets[0]=gbm_bo_get_offset(bo,0);init.modifiers[0]=DRM_FORMAT_MOD_LINEAR;
    auto* entry=wpe_dmabuf_pool_entry_create(&init);
    if(!entry){close(fd);gbm_bo_destroy(bo);p.failed=true;return nullptr;}
    wpe_dmabuf_pool_entry_set_user_data(entry,new PoolEntry{bo,fd});p.entries.push_back(entry);
    if(p.entries.size()==1)std::fprintf(stderr,"Tube WPE: GBM pool %dx%d stride=%u\n",p.w,p.h,stride);
    return entry;
}
void destroyPoolEntry(void* context,wpe_dmabuf_pool_entry* entry){
    auto& p=*static_cast<Panel*>(context);
    auto it=std::find(p.entries.begin(),p.entries.end(),entry);if(it==p.entries.end())return;
    p.entries.erase(it);auto* b=static_cast<PoolEntry*>(wpe_dmabuf_pool_entry_get_user_data(entry));
    if(b){close(b->fd);gbm_bo_destroy(b->bo);delete b;}
    wpe_dmabuf_pool_entry_destroy(entry);
}
void commitPoolEntry(void* context,wpe_dmabuf_pool_entry* entry){
    auto& p=*static_cast<Panel*>(context);
    if(std::find(p.entries.begin(),p.entries.end(),entry)==p.entries.end()){p.failed=true;return;}
    auto* b=static_cast<PoolEntry*>(wpe_dmabuf_pool_entry_get_user_data(entry));
    uint32_t stride=0;void* mapData=nullptr;
    auto* bytes=static_cast<const uint8_t*>(gbm_bo_map(b->bo,0,0,p.w,p.h,GBM_BO_TRANSFER_READ,&stride,&mapData));
    if(bytes&&stride>=static_cast<unsigned>(p.w*4)){
        for(int y=0;y<p.h;++y)std::memcpy(p.pixels.data()+size_t(y)*p.w,bytes+size_t(y)*stride,size_t(p.w)*4);
        p.dirty=true;++p.frames;
        if(p.frames==1)std::fprintf(stderr,"Tube WPE: first DMA-BUF frame %dx%d\n",p.w,p.h);
    }else{std::fprintf(stderr,"Tube WPE: GBM readback failed\n");p.failed=true;}
    if(bytes)gbm_bo_unmap(b->bo,mapData);
    wpe_view_backend_dmabuf_pool_fdo_dispatch_release_entry(p.pool,entry);p.frame_pending=true;
}
const wpe_view_backend_dmabuf_pool_fdo_client poolClient{createPoolEntry,destroyPoolEntry,commitPoolEntry,nullptr,nullptr,nullptr,nullptr};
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
            if(p.frames==1)std::fprintf(stderr,"Tube WPE: first SHM frame %dx%d\n",p.w,p.h);
        }else p.failed=true;
        wl_shm_buffer_end_access(shm);
    }else p.failed=true;
    wpe_view_backend_exportable_fdo_dispatch_release_shm_exported_buffer(p.exporter,buffer);
    p.frame_pending=true;
}
const wpe_view_backend_exportable_fdo_client client{nullptr,nullptr,exportShm,nullptr,nullptr};

bool createView(Panel& p){
    p.pixels.resize(size_t(p.w)*p.h);
    if(renderDevice.gbm){
        p.pool=wpe_view_backend_dmabuf_pool_fdo_create(&poolClient,&p,p.w,p.h);
        if(!p.pool)return false;
        p.backend=wpe_view_backend_dmabuf_pool_fdo_get_view_backend(p.pool);
    }else{
        p.exporter=wpe_view_backend_exportable_fdo_create(&client,&p,p.w,p.h);
        if(!p.exporter)return false;
        p.backend=wpe_view_backend_exportable_fdo_get_view_backend(p.exporter);
    }
    if(!p.backend)return false;
    wpe_view_backend_dispatch_set_size(p.backend,p.w,p.h);
    auto* wk=p.pool?webkit_web_view_backend_new(p.backend,reinterpret_cast<GDestroyNotify>(wpe_view_backend_dmabuf_pool_fdo_destroy),p.pool):
        webkit_web_view_backend_new(p.backend,reinterpret_cast<GDestroyNotify>(wpe_view_backend_exportable_fdo_destroy),p.exporter);
    if(!wk)return false;
    p.view=WEBKIT_WEB_VIEW(g_object_new(WEBKIT_TYPE_WEB_VIEW,"backend",wk,nullptr));
    if(!p.view)return false;
    auto* settings=webkit_web_view_get_settings(p.view);
    // The only production page is the local Tube UI; the player is inserted
    // only when the user selects a video. Allow that selection to carry
    // through the async local request to the direct media elements.
    webkit_settings_set_media_playback_requires_user_gesture(settings,FALSE);
    webkit_settings_set_media_playback_allows_inline(settings,TRUE);
    webkit_settings_set_enable_fullscreen(settings,TRUE);
    // Each WPE view already owns a fixed panel-sized offscreen surface. DOM
    // fullscreen needs no second window, modeset, or DRM ownership handoff.
    // Without this callback libwpe's platform_set_fullscreen returns false.
    wpe_view_backend_set_fullscreen_handler(p.backend,+[](void* ctx,bool enable)->bool{
        auto& panel=*static_cast<Panel*>(ctx);
        panel.fullscreen=enable;
        std::fprintf(stderr,"Tube WPE: panel fullscreen=%d %dx%d\n",enable?1:0,panel.w,panel.h);
        return true;
    },&p);
    g_signal_connect(p.view,"web-process-terminated",G_CALLBACK(+[](WebKitWebView*,WebKitWebProcessTerminationReason reason,gpointer ctx){
        std::fprintf(stderr,"Tube WPE: web process terminated reason=%d\n",int(reason));static_cast<Panel*>(ctx)->failed=true;
    }),&p);
    wpe_view_backend_add_activity_state(p.backend,wpe_view_activity_state_visible|wpe_view_activity_state_in_window|wpe_view_activity_state_focused);
    return true;
}
bool createPanel(Panel& p,int display,const char* title){
    SDL_Rect b{};if(SDL_GetDisplayBounds(display,&b)!=0||!((b.w==640&&b.h==480)||(b.w==1024&&b.h==768))){
        std::fprintf(stderr,"RG DS host requires the expected 640x480 or 1024x768 panels\n");return false;
    }
    p.window=SDL_CreateWindow(title,SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),b.w,b.h,SDL_WINDOW_FULLSCREEN_DESKTOP);
    if(!p.window)return false;
    p.id=SDL_GetWindowID(p.window);
    SDL_GetWindowSize(p.window,&p.windowW,&p.windowH);
    if(p.windowW<=0||p.windowH<=0)return false;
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
    if(p.frame_pending&&p.pacer.complete()){if(p.pool)wpe_view_backend_dmabuf_pool_fdo_dispatch_frame_complete(p.pool);else wpe_view_backend_exportable_fdo_dispatch_frame_complete(p.exporter);p.frame_pending=false;}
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
// Worker owns only WPE SHM; owner controls the visible lower frame. No SDL
// window, raw DRM master, controller device or game audio device is opened here.
int lowerLoop(tube::FrameMailbox& box,int touchFd,std::uint64_t generation,bool synthetic){
    using namespace tube;
    if(!initializeRenderer())return 3;
    Panel p;p.w=lowerWidth;p.h=lowerHeight;
    // Game and compositor share a small SoC. Keep standalone views at their
    // existing cadence; give the in-game browser a 30 Hz completion cadence.
    if(!synthetic)p.pacer=tube::FramePacer(std::chrono::milliseconds(33));
    if(!createView(p))return 3;
    if(synthetic){
        webkit_web_view_load_html(p.view,"<!doctype html><html><body style='margin:0;background:#ff4157;height:100vh' onclick=\"document.body.style.background='#0000ff'\"></body></html>","http://127.0.0.1/");
    }else webkit_web_view_load_uri(p.view,"http://127.0.0.1:8765/?panel=lower");
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    while(box.active(generation)&&(!synthetic||std::chrono::steady_clock::now()<end)){
        for(int i=0;i<32;++i){
            TouchMessage t{};auto result=readTouch(touchFd,generation,t);
            if(result==TouchRead::none)break;
            if(result==TouchRead::closed)return 0;
            if(result==TouchRead::invalid)return 5;
            pointer(p,t.x,t.y,static_cast<int>(t.kind));
        }
        pump();if(p.failed)return 4;
        if(!p.frames&&std::chrono::steady_clock::now()>=end){std::fprintf(stderr,"Tube WPE: lower first-frame timeout\n");return 4;}
        if(p.dirty)box.publish(generation,p.pixels.data(),p.pixels.size());
        present(p);std::this_thread::sleep_for(std::chrono::milliseconds(synthetic||p.frame_pending?4:8));
    }
    return 0;
}
int selftestLowerMailbox(){
    using namespace tube;
    LowerEndpoints e;if(!e.create(1))return 2;
    pid_t child=fork();if(child<0)return 2;
    if(child==0){
        ::close(e.ownerFd());
        int result=lowerLoop(*e.mailbox(),e.workerFd(),1,true);
        _exit(result);
    }
    e.closeWorkerCopy();
    std::vector<std::uint32_t> pixels(lowerPixels);std::uint64_t last=0;bool pinkSeen=false,ok=false;
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    while(std::chrono::steady_clock::now()<end){
        if(e.mailbox()->readLatest(1,pixels.data(),pixels.size(),last)){
            const auto pink=std::count_if(pixels.begin(),pixels.end(),[](uint32_t px){return ((px>>16)&255)>240&&((px>>8)&255)>=55&&((px>>8)&255)<=80&&(px&255)>=70&&(px&255)<=100;});
            const auto blue=std::count_if(pixels.begin(),pixels.end(),[](uint32_t px){return (px&255)>240&&((px>>16)&255)<15&&((px>>8)&255)<15;});
            if(!pinkSeen&&static_cast<size_t>(pink)>pixels.size()/2){
                pinkSeen=true;
                if(!e.sendTouch({1,TouchKind::move,320,240})||!e.sendTouch({1,TouchKind::down,320,240})||!e.sendTouch({1,TouchKind::up,320,240}))break;
            }
            if(pinkSeen&&static_cast<size_t>(blue)>pixels.size()/2){ok=true;std::printf("TUBE_WPE_LOWER_TOUCH_IPC_OK 640x480 seq=%llu blue=%zu\n",static_cast<unsigned long long>(last),static_cast<size_t>(blue));break;}
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    e.mailbox()->close();
    int status=0;pid_t waited=0;
    auto stop=std::chrono::steady_clock::now()+std::chrono::seconds(3);
    while((waited=waitpid(child,&status,WNOHANG))==0&&std::chrono::steady_clock::now()<stop)std::this_thread::sleep_for(std::chrono::milliseconds(10));
    if(waited==0){kill(child,SIGKILL);waitpid(child,&status,0);ok=false;}
    if(!ok)std::fprintf(stderr,"lower IPC touch test failed pinkSeen=%d seq=%llu\n",pinkSeen,static_cast<unsigned long long>(last));
    return ok&&waited==child&&WIFEXITED(status)&&WEXITSTATUS(status)==0?0:7;
}
// Standalone application: one nonroot WPE process, two bounded panel
// mailboxes. Root owner draws and handles input; browser never owns DRM.
int dualLoop(tube::FrameMailbox& topBox,int topFd,tube::FrameMailbox& bottomBox,int bottomFd,
             std::uint64_t generation,bool synthetic){
    using namespace tube;
    if(!initializeRenderer())return 3;
    Panel panels[2];FrameMailbox* boxes[2]={&topBox,&bottomBox};int fds[2]={topFd,bottomFd};
    for(int i=0;i<2;++i){
        if(!createView(panels[i]))return 3;
        if(synthetic)webkit_web_view_load_html(panels[i].view,i==0?
            "<html><body style='margin:0;background:#ff4157;height:100vh'></body></html>":
            "<html><body style='margin:0;background:#00ff00;height:100vh' onclick=\"document.body.style.background='#0000ff'\"></body></html>",
            "http://127.0.0.1/");
        else webkit_web_view_load_uri(panels[i].view,i==0?"http://127.0.0.1:8765/?panel=top":"http://127.0.0.1:8765/?panel=lower");
    }
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    while(topBox.active(generation)&&bottomBox.active(generation)&&(!synthetic||std::chrono::steady_clock::now()<end)){
        for(int i=0;i<2;++i){
            for(int n=0;n<32;++n){
                TouchMessage t{};auto result=readTouch(fds[i],generation,t);
                if(result==TouchRead::none)break;
                if(result==TouchRead::closed)return 0;
                if(result==TouchRead::invalid)return 5;
                pointer(panels[i],t.x,t.y,static_cast<int>(t.kind));
            }
        }
        pump();
        for(int i=0;i<2;++i){
            auto& p=panels[i];if(p.failed)return 4;
            if(!p.frames&&std::chrono::steady_clock::now()>=end){std::fprintf(stderr,"Tube WPE: panel %d first-frame timeout\n",i);return 4;}
            if(p.dirty)boxes[i]->publish(generation,p.pixels.data(),p.pixels.size());
            present(p);
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(4));
    }
    return 0;
}
int runDualWorker(const char* raw){
    using namespace tube;
    if(!raw||!*raw)return 2;
    for(const char* c=raw;*c;++c)if(*c<'0'||*c>'9')return 2;
    char* end=nullptr;errno=0;std::uint64_t gen=std::strtoull(raw,&end,10);
    if(errno||!gen||!end||*end)return 2;
#if defined(SYS_close_range)
    if(syscall(SYS_close_range,7U,UINT_MAX,0U)<0)return 2;
#elif defined(__GLIBC_PREREQ)
#if __GLIBC_PREREQ(2,34)
    if(::close_range(7U,UINT_MAX,0)<0)return 2;
#else
    return 2;
#endif
#else
    return 2;
#endif
    for(int fd=3;fd<=6;++fd)if(!markCloexec(fd))return 2;
    if(!validPeer(4)||!validPeer(6))return 2;
    auto* top=mapExisting(3);auto* bottom=mapExisting(5);
    close(3);close(5);
    if(!top||!bottom||!top->active(gen)||!bottom->active(gen)){
        if(top)munmap(top,sizeof(FrameMailbox));
        if(bottom)munmap(bottom,sizeof(FrameMailbox));
        return 2;
    }
    int result=dualLoop(*top,4,*bottom,6,gen,false);
    munmap(top,sizeof(FrameMailbox));munmap(bottom,sizeof(FrameMailbox));close(4);close(6);
    return result;
}
int selftestDualMailbox(){
    using namespace tube;
    LowerEndpoints a,b;if(!a.create(1)||!b.create(1))return 2;
    auto pid=fork();if(pid<0)return 2;
    if(pid==0){
        close(a.ownerFd());close(b.ownerFd());
        _exit(dualLoop(*a.mailbox(),a.workerFd(),*b.mailbox(),b.workerFd(),1,true));
    }
    a.closeWorkerCopy();b.closeWorkerCopy();
    std::vector<std::uint32_t> top(lowerPixels),bottom(lowerPixels);
    std::uint64_t ta=0,tb=0;bool pink=false,green=false,clicked=false,ok=false;
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(35);
    auto mostly=[](const auto& v,int r,int g,int b){
        return std::count_if(v.begin(),v.end(),[&](auto px){
            return std::abs(int((px>>16)&255)-r)<12&&std::abs(int((px>>8)&255)-g)<12&&std::abs(int(px&255)-b)<12;
        })>static_cast<std::ptrdiff_t>(v.size()/2);
    };
    while(std::chrono::steady_clock::now()<end){
        if(a.mailbox()->readLatest(1,top.data(),top.size(),ta))pink=mostly(top,255,65,87);
        if(b.mailbox()->readLatest(1,bottom.data(),bottom.size(),tb)){
            if(!clicked)green=mostly(bottom,0,255,0);
            else if(mostly(bottom,0,0,255)&&pink){ok=true;break;}
        }
        if(pink&&green&&!clicked){
            clicked=b.sendTouch({1,TouchKind::move,320,240})&&b.sendTouch({1,TouchKind::down,320,240})&&b.sendTouch({1,TouchKind::up,320,240});
            if(!clicked)break;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    a.mailbox()->close();b.mailbox()->close();
    int status=0;pid_t waited=0;auto until=std::chrono::steady_clock::now()+std::chrono::seconds(3);
    while((waited=waitpid(pid,&status,WNOHANG))==0&&std::chrono::steady_clock::now()<until)std::this_thread::sleep_for(std::chrono::milliseconds(10));
    if(waited==0){kill(pid,SIGKILL);waitpid(pid,&status,0);ok=false;}
    if(ok&&waited==pid&&WIFEXITED(status)&&WEXITSTATUS(status)==0){std::puts("TUBE_WPE_DUAL_TOUCH_IPC_OK distinct top/lower frames and lower-only touch");return 0;}
    std::fprintf(stderr,"Tube WPE dual test failed: top=%llu lower=%llu pink=%d green=%d clicked=%d child=%d\n",(unsigned long long)ta,(unsigned long long)tb,pink,green,clicked,status);
    return 7;
}
int runLowerWorker(const char* raw){
    using namespace tube;
    if(!raw||!*raw)return 2;
    for(const char* c=raw;*c;++c)if(*c<'0'||*c>'9')return 2;
    char* end=nullptr;errno=0;std::uint64_t gen=std::strtoull(raw,&end,10);
    if(errno||!gen||!end||*end)return 2;
    // No inherited game/control descriptors beyond the two explicit IPC fds.
    // Some Buildroot kernel-header editions omit SYS_close_range even
    // though the staged glibc exports close_range. Keep the strict fd boundary.
#if defined(SYS_close_range)
    if(syscall(SYS_close_range,5U,UINT_MAX,0U)<0)return 2;
#elif defined(__GLIBC_PREREQ)
#if __GLIBC_PREREQ(2,34)
    if(::close_range(5U,UINT_MAX,0)<0)return 2;
#else
    return 2;
#endif
#else
    return 2;
#endif
    if(!markCloexec(lowerFrameFd)||!markCloexec(lowerTouchFd)||!validPeer(lowerTouchFd))return 2;
    auto* box=mapExisting(lowerFrameFd);if(!box)return 2;
    ::close(lowerFrameFd);
    if(!box->active(gen)){munmap(box,sizeof(FrameMailbox));return 2;}
    int result=lowerLoop(*box,lowerTouchFd,gen,false);
    munmap(box,sizeof(FrameMailbox));::close(lowerTouchFd);return result;
}
}
int main(int argc,char** argv){
    bool lowerWorker=argc==3&&std::string(argv[1])=="--rgds-lower-offscreen";
    bool dualWorker=argc==3&&std::string(argv[1])=="--rgds-dual-offscreen";
    bool dualTest=argc==2&&std::string(argv[1])=="--self-test-dual-mailbox";
    bool videoTest=argc==2&&std::string(argv[1])=="--self-test-video";
    bool lowerTest=argc==2&&std::string(argv[1])=="--self-test-lower-mailbox";
    bool test=dualTest||lowerTest||videoTest||(argc==2&&std::string(argv[1])=="--self-test");
    // In-game worker accepts only owner-managed offscreen IPC, never a second DRM master.
    if(!test&&!lowerWorker&&!dualWorker&&(argc!=2||std::string(argv[1])!="--rgds-standalone")){std::fprintf(stderr,"Use --rgds-standalone, --rgds-lower-offscreen GENERATION (owner-managed fds 3/4), or local self-test\n");return 2;}
    if(!test && (geteuid()==0||std::getenv("WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS"))){
        std::fprintf(stderr,"Refusing browsing as root or with WebKit sandbox override\n");return 2;
    }
    if(lowerWorker||dualWorker){
        const char* run=std::getenv("XDG_RUNTIME_DIR");
        const char* config=std::getenv("ALSA_CONFIG_PATH");
        auto socket=run&&config?tube::videoAudioSandboxPath(run,config,geteuid(),getegid()):std::nullopt;
        if(!socket){std::fprintf(stderr,"Tube WPE: private video audio scope invalid\n");return 2;}
        webkit_web_context_add_path_to_sandbox(webkit_web_context_get_default(),socket->c_str(),TRUE);
        std::fprintf(stderr,"Tube WPE: scoped audio socket exposed\n");
    }
    if(dualTest)return selftestDualMailbox();
    if(dualWorker)return runDualWorker(argv[2]);
    if(lowerTest)return selftestLowerMailbox();
    if(lowerWorker)return runLowerWorker(argv[2]);
    if(!initializeRenderer())return 3;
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
                    if(e.type==SDL_MOUSEMOTION||e.type==SDL_MOUSEBUTTONDOWN||e.type==SDL_MOUSEBUTTONUP){uint32_t id=e.type==SDL_MOUSEMOTION?e.motion.windowID:e.button.windowID;Panel* p=id==top.id?&top:(id==bottom.id?&bottom:nullptr);if(!p)continue;if(e.type==SDL_MOUSEMOTION)pointer(*p,e.motion.x*p->w/p->windowW,e.motion.y*p->h/p->windowH,0);else if(e.button.button==SDL_BUTTON_LEFT)pointer(*p,e.button.x*p->w/p->windowW,e.button.y*p->h/p->windowH,e.type==SDL_MOUSEBUTTONDOWN?1:2);}
                    if(e.type==SDL_FINGERDOWN||e.type==SDL_FINGERMOTION||e.type==SDL_FINGERUP){Panel* p=e.tfinger.windowID==top.id?&top:(e.tfinger.windowID==bottom.id?&bottom:nullptr);if(!p)continue;pointer(*p,int(e.tfinger.x*p->w),int(e.tfinger.y*p->h),e.type==SDL_FINGERDOWN?1:(e.type==SDL_FINGERUP?2:0));}
                }
                present(top);present(bottom);SDL_Delay(4);
            }
            if(top.failed||bottom.failed)status=5;
        }
    }
    SDL_Quit();return status;
}
