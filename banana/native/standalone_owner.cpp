// Immutable firmware-side standalone app owner. GPL-3.0-only.
// System SDL draws two panels; only the separate nonroot process browses.
#include "rgds_runtime_profile.hpp"
#include "alsa_sink.hpp"
#include "lower_ipc.hpp"
#include "standalone_touch.hpp"
#ifdef TUBE_DUOLITE
#include "duolite_display.hpp"
#endif
#include <SDL.h>
#include <array>
#include <csignal>
#include <cstdio>
namespace {
using namespace tube;
volatile sig_atomic_t stopRequested=0;
void stopSignal(int){stopRequested=1;}
struct View {
    SDL_Window* window=nullptr;SDL_Renderer* renderer=nullptr;SDL_Texture* texture=nullptr;
    int w=0,h=0;Uint32 id=0;
#ifdef TUBE_DUOLITE
    int outputW=0,outputH=0; bool upper=false,rotate=false;
#endif
    std::vector<std::uint32_t> pixels=std::vector<std::uint32_t>(lowerPixels);
    std::uint64_t sequence=0;
    bool cursorVisible=false,cursorDirty=false;int cursorX=320,cursorY=240;
    void cursor(bool show,int x,int y){cursorVisible=show;cursorX=x;cursorY=y;cursorDirty=true;}
    ~View(){if(texture)SDL_DestroyTexture(texture);if(renderer)SDL_DestroyRenderer(renderer);if(window)SDL_DestroyWindow(window);}
    bool open(int display,int panel=0){
        SDL_Rect b{};
        #ifdef TUBE_DUOLITE
        upper=panel==0;
        if(SDL_GetDisplayBounds(display,&b)!=0||!(upper?duolite::upperMode(b.w,b.h):duolite::lowerMode(b.w,b.h))){
#else
        (void)panel;
        if(SDL_GetDisplayBounds(display,&b)!=0||!((b.w==640&&b.h==480)||(b.w==1024&&b.h==768))){
#endif
            std::fprintf(stderr,"Tube owner: unsupported display %d %dx%d: %s\n",display,b.w,b.h,SDL_GetError());return false;
        }
        window=SDL_CreateWindow("Tube-AIO",SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),SDL_WINDOWPOS_UNDEFINED_DISPLAY(display),b.w,b.h,SDL_WINDOW_FULLSCREEN_DESKTOP);
        if(!window){std::fprintf(stderr,"Tube owner: display %d window: %s\n",display,SDL_GetError());return false;}
        SDL_GetWindowSize(window,&w,&h);id=SDL_GetWindowID(window);
        if(w<=0||h<=0)return false;
        renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_ACCELERATED);
        if(!renderer)renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_SOFTWARE);
        if(!renderer){std::fprintf(stderr,"Tube owner: display %d renderer: %s\n",display,SDL_GetError());return false;}
        #ifdef TUBE_DUOLITE
        if(SDL_GetRendererOutputSize(renderer,&outputW,&outputH)!=0||outputW<=0||outputH<=0)return false;
        if(!(upper?duolite::upperMode(outputW,outputH):duolite::lowerMode(outputW,outputH)))return false;
        rotate=upper&&duolite::portrait(outputW,outputH);
        std::fprintf(stderr,"Tube Duo panel=%d SDL=%dx%d scanout=%dx%d rotate=%d\n",panel,w,h,outputW,outputH,rotate?270:0);
#endif
        texture=SDL_CreateTexture(renderer,SDL_PIXELFORMAT_ARGB8888,SDL_TEXTUREACCESS_STREAMING,640,480);
        if(!texture){std::fprintf(stderr,"Tube owner: display %d texture: %s\n",display,SDL_GetError());return false;}
        SDL_SetTextureBlendMode(texture,SDL_BLENDMODE_NONE);
        SDL_SetRenderDrawColor(renderer,0,0,0,255);SDL_RenderClear(renderer);SDL_RenderPresent(renderer);
        return true;
    }
    bool draw(FrameMailbox& box,std::uint64_t gen){
        bool first=sequence==0;
        bool fresh=box.readLatest(gen,pixels.data(),pixels.size(),sequence);
        if(!fresh&&(!cursorDirty||!sequence))return true;
                if(fresh&&SDL_UpdateTexture(texture,nullptr,pixels.data(),640*4)!=0)return false;
#ifdef TUBE_DUOLITE
        auto dst=duolite::destination(outputW,outputH,upper);
        SDL_Rect rect{dst.x,dst.y,dst.w,dst.h};
        SDL_SetRenderDrawColor(renderer,0,0,0,255);SDL_RenderClear(renderer);
        if(SDL_RenderCopyEx(renderer,texture,nullptr,&rect,dst.angle,nullptr,SDL_FLIP_NONE)!=0)return false;
#else
        if(SDL_RenderCopy(renderer,texture,nullptr,nullptr)!=0)return false;
#endif
                if(cursorVisible){
#ifdef TUBE_DUOLITE
            auto point=duolite::cursor(cursorX,cursorY,outputW,outputH,rotate);int cx=point.x,cy=point.y;
#else
            int cx=cursorX*w/640,cy=cursorY*h/480;
#endif
            SDL_SetRenderDrawColor(renderer,0,0,0,255);SDL_Rect outer{cx-9,cy-9,18,18};SDL_RenderDrawRect(renderer,&outer);
            SDL_SetRenderDrawColor(renderer,255,255,255,255);SDL_Rect inner{cx-8,cy-8,16,16};SDL_RenderDrawRect(renderer,&inner);
        }
        cursorDirty=false;
        SDL_RenderPresent(renderer);
        if(first)std::fprintf(stderr,"Tube owner: first panel frame window=%u sequence=%llu\n",id,(unsigned long long)sequence);
        return true;
    }
};
class DualWorker {
    LowerEndpoints ends_[2];
    pid_t pid_=-1;
    static constexpr std::uint64_t generation=1;
public:
    ~DualWorker(){stop();}
    bool start(const WorkerProfile& p){
        if(!p.uid||!p.gid||p.audioConfig!=p.runtime+"/tube-video.conf"||!ends_[0].create(generation)||!ends_[1].create(generation))return false;
        std::array<int,4> fds={ends_[0].frameFd(),ends_[0].workerFd(),ends_[1].frameFd(),ends_[1].workerFd()};
        std::array<int,4> copies;copies.fill(-1);
        bool ok=true;for(std::size_t i=0;i<4;++i){copies[i]=fcntl(fds[i],F_DUPFD_CLOEXEC,7);if(copies[i]<0){ok=false;break;}}
        posix_spawn_file_actions_t actions;bool init=ok&&posix_spawn_file_actions_init(&actions)==0;
        int rc=init?0:EINVAL;
        if(!rc)rc=posix_spawn_file_actions_addopen(&actions,0,"/dev/null",O_RDONLY,0);
        for(int i=0;i<4&&!rc;++i)rc=posix_spawn_file_actions_adddup2(&actions,copies[i],3+i);
        if(!rc)rc=posix_spawn_file_actions_addclosefrom_np(&actions,7);
        std::vector<std::string> args={"/usr/bin/setpriv","--reuid",std::to_string(p.uid),"--regid",std::to_string(p.gid),
            "--clear-groups","--no-new-privs","--","/run/banana/tube-runtime/app/rgds/dual-launch.sh","--rgds-dual-offscreen","1"};
        std::vector<std::string> env={"PATH=/usr/bin:/bin","LANG=C.UTF-8","HOME="+p.home,"XDG_RUNTIME_DIR="+p.runtime,"ALSA_CONFIG_PATH="+p.audioConfig};
        std::vector<char*> av,ev;for(auto& x:args)av.push_back(x.data());av.push_back(nullptr);
        for(auto& x:env)ev.push_back(x.data());
        ev.push_back(nullptr);
        if(!rc)rc=posix_spawn(&pid_,av[0],&actions,nullptr,av.data(),ev.data());
        if(init)posix_spawn_file_actions_destroy(&actions);
        for(int fd:copies)if(fd>=0)close(fd);
        if(rc||pid_<=0){pid_=-1;return false;}
        ends_[0].closeWorkerCopy();ends_[1].closeWorkerCopy();return true;
    }
    bool live(){
        if(pid_<=0)return false;
        int st=0;auto n=waitpid(pid_,&st,WNOHANG);
        if(n==0||(n<0&&errno==EINTR))return true;
        if(n==pid_)std::fprintf(stderr,"Tube owner: worker exited status=%d signal=%d\n",WIFEXITED(st)?WEXITSTATUS(st):-1,WIFSIGNALED(st)?WTERMSIG(st):0);
        pid_=-1;return false;
    }
    bool draw(int i,View& view){auto* box=ends_[i].mailbox();return box&&view.draw(*box,generation);}
    bool touch(int i,TouchKind kind,int x,int y){return ends_[i].sendTouch({generation,kind,x,y});}
    void stop(){
        for(auto& e:ends_)e.reset();
        if(live()){
            auto until=std::chrono::steady_clock::now()+std::chrono::milliseconds(500);
            while(live()&&std::chrono::steady_clock::now()<until)std::this_thread::sleep_for(std::chrono::milliseconds(10));
            if(live()){kill(pid_,SIGKILL);int st;while(waitpid(pid_,&st,0)<0&&errno==EINTR){}pid_=-1;}
        }
    }
};
int run(RgdsGameLaunchProfile& profile){
    SDL_SetHint(SDL_HINT_TOUCH_MOUSE_EVENTS,"0");SDL_SetHint(SDL_HINT_MOUSE_TOUCH_EVENTS,"0");
    if(SDL_Init(SDL_INIT_VIDEO|SDL_INIT_EVENTS|SDL_INIT_GAMECONTROLLER)!=0){std::fprintf(stderr,"Tube owner: SDL init: %s\n",SDL_GetError());return 3;}
    #ifdef TUBE_DUOLITE
    SDL_GameControllerAddMappingsFromFile("/usr/share/banana/portmaster/gamecontrollerdb-duolite.txt");
#endif
    std::vector<SDL_GameController*> controllers;
    for(int i=0;i<SDL_NumJoysticks();++i)if(SDL_IsGameController(i))if(auto* c=SDL_GameControllerOpen(i))controllers.push_back(c);
    int result=4;
    {
        View views[2];
        const int displays=SDL_GetNumVideoDisplays();
        std::fprintf(stderr,"Tube owner: SDL video=%s displays=%d\n",SDL_GetCurrentVideoDriver()?SDL_GetCurrentVideoDriver():"unknown",displays);
        #ifdef TUBE_DUOLITE
        int top=-1,bottom=-1;
        for(int i=0;i<displays;++i){SDL_Rect bounds{}; if(SDL_GetDisplayBounds(i,&bounds))continue;
            if(duolite::upperMode(bounds.w,bounds.h))top=i;
            else if(duolite::lowerMode(bounds.w,bounds.h))bottom=i;
        }
        if(displays==2&&top>=0&&bottom>=0&&top!=bottom&&views[0].open(top,0)&&views[1].open(bottom,1)){
#else
        if(displays==2&&views[0].open(0)&&views[1].open(1)){
#endif
            PreviewHost host;GameAudioSession<AlsaSink> audio;DualWorker worker;
            const bool hostOk=host.startStandalone({profile.worker.home,profile.worker.runtime,profile.worker.uid,profile.worker.gid});
            const bool audioOk=hostOk&&audio.start(profile.game,profile.video,profile.gameDir,profile.route,profile.gameGeneration,profile.firstVideoGeneration);
            const bool videoOk=audioOk&&audio.beginVideo(profile.worker);
            const bool workerOk=videoOk&&worker.start(profile.worker);
            std::fprintf(stderr,"Tube owner: startup host=%d audio=%d video=%d worker=%d\n",hostOk,audioOk,videoOk,workerOk);
            if(workerOk){
                audio.gains({0,100});result=0;
                const char* first=std::getenv("SDL_KMSDRM_FIRST");
                                const bool dsi2First=!first||std::string_view(first)!="DSI-1";
#ifdef TUBE_DUOLITE
                constexpr auto selectButton=SDL_CONTROLLER_BUTTON_A,exitButton=SDL_CONTROLLER_BUTTON_B;
#else
                constexpr auto selectButton=SDL_CONTROLLER_BUTTON_B,exitButton=SDL_CONTROLLER_BUTTON_A;
#endif
                TouchContact contacts[2];bool touchLogged[2]={false,false},unmappedLogged=false;
                int cursorPanel=1,px=320,py=240;
                std::fprintf(stderr,"Tube owner: SDL touch devices=%d; first connector=%s\n",SDL_GetNumTouchDevices(),dsi2First?"DSI-2":"DSI-1");
                while(!stopRequested&&profile.awake()&&profile.runtimeReady()&&audio.ready()&&host.ready()&&worker.live()){
                    SDL_Event e;
                    while(SDL_PollEvent(&e)){
                        if(e.type==SDL_QUIT||(e.type==SDL_KEYDOWN&&e.key.keysym.sym==SDLK_ESCAPE)||
                           (e.type==SDL_CONTROLLERBUTTONDOWN&&(e.cbutton.button==exitButton||e.cbutton.button==SDL_CONTROLLER_BUTTON_BACK))){
                            stopRequested=1;break;
                        }
                        // RG DS Nintendo face layout: SDL B/east is physical A,
                        // SDL A/south is physical B. A selects, B exits.
                        if(e.type==SDL_CONTROLLERBUTTONDOWN){
                            int dx=0,dy=0;bool select=false,switchPanel=false;
                            switch(e.cbutton.button){
                                case SDL_CONTROLLER_BUTTON_DPAD_LEFT:dx=-24;break;
                                case SDL_CONTROLLER_BUTTON_DPAD_RIGHT:dx=24;break;
                                case SDL_CONTROLLER_BUTTON_DPAD_UP:dy=-24;break;
                                case SDL_CONTROLLER_BUTTON_DPAD_DOWN:dy=24;break;
                                case selectButton:select=true;break;
                                case SDL_CONTROLLER_BUTTON_LEFTSHOULDER:case SDL_CONTROLLER_BUTTON_RIGHTSHOULDER:switchPanel=true;break;
                                default:break;
                            }
                            if(dx||dy||select||switchPanel){
                                if(switchPanel){views[cursorPanel].cursor(false,px,py);cursorPanel=1-cursorPanel;}
                                px=std::clamp(px+dx,0,639);py=std::clamp(py+dy,0,479);views[cursorPanel].cursor(true,px,py);
                                worker.touch(cursorPanel,TouchKind::move,px,py);
                                if(select&&(!worker.touch(cursorPanel,TouchKind::down,px,py)||!worker.touch(cursorPanel,TouchKind::up,px,py))){stopRequested=1;break;}
                            }
                            continue;
                        }
                        Uint32 id=0;int x=0,y=0;TouchKind kind=TouchKind::move;bool touch=false,normalized=false;
                        int physical=-1;
                        if(e.type==SDL_MOUSEMOTION){id=e.motion.windowID;x=e.motion.x;y=e.motion.y;touch=true;}
                        else if((e.type==SDL_MOUSEBUTTONDOWN||e.type==SDL_MOUSEBUTTONUP)&&e.button.button==SDL_BUTTON_LEFT){
                            id=e.button.windowID;x=e.button.x;y=e.button.y;kind=e.type==SDL_MOUSEBUTTONDOWN?TouchKind::down:TouchKind::up;touch=true;
                        }else if(e.type==SDL_FINGERDOWN||e.type==SDL_FINGERMOTION||e.type==SDL_FINGERUP){
                            id=e.tfinger.windowID;
                            if(!touchCoordinates(e.tfinger.x,e.tfinger.y,x,y))continue;
                            physical=panelForEvdevTouch(e.tfinger.touchId,dsi2First);
                            kind=e.type==SDL_FINGERDOWN?TouchKind::down:e.type==SDL_FINGERUP?TouchKind::up:TouchKind::move;touch=normalized=true;
                        }
                                                int i=physical>=0?physical:id==views[0].id?0:id==views[1].id?1:-1;
#ifdef TUBE_DUOLITE
                        if(normalized){i=physical;if(i>=0){auto mapped=duolite::pointer(e.tfinger.x,e.tfinger.y,i==0);x=mapped.x;y=mapped.y;}}
#endif
                        if(normalized){
                            if(i<0){if(!unmappedLogged){std::fprintf(stderr,"Tube owner: unmapped SDL touch (window=%u device=%lld)\n",id,(long long)e.tfinger.touchId);unmappedLogged=true;}continue;}
                            if(!contacts[i].accept(kind,e.tfinger.touchId,e.tfinger.fingerId))continue;
                            views[0].cursor(false,px,py);views[1].cursor(false,px,py);
                            if(!touchLogged[i]){std::fprintf(stderr,"Tube owner: touch routed panel=%d window=%u via=%s\n",i,id,physical>=0?"evdev":"window");touchLogged[i]=true;}
                            if(kind==TouchKind::down)worker.touch(i,TouchKind::move,x,y);
                        }
                                                if(touch&&i>=0){if(!normalized){
#ifdef TUBE_DUOLITE
                            auto p=duolite::pointer(float(x)/views[i].w,float(y)/views[i].h,views[i].rotate);x=p.x;y=p.y;
#else
                            x=std::clamp(x*640/views[i].w,0,639);y=std::clamp(y*480/views[i].h,0,479);
#endif
                        }
                            if(!worker.touch(i,kind,x,y)&&kind!=TouchKind::move){stopRequested=1;break;}
                        }
                    }
                    if(!worker.draw(0,views[0])||!worker.draw(1,views[1])){result=5;break;}
                    SDL_Delay(4);
                }
            }
            if(workerOk&&!stopRequested&&(!views[0].sequence||!views[1].sequence))result=6;
            std::fprintf(stderr,"Tube owner: closing session result=%d frames=%llu/%llu\n",result,(unsigned long long)views[0].sequence,(unsigned long long)views[1].sequence);
            worker.stop();audio.stop();host.stop();
        }
    }
    for(auto* c:controllers)SDL_GameControllerClose(c);
    SDL_Quit();return result;
}
}
#ifdef TUBE_DUOLITE
static bool geometryPixels(int w,int h,bool upper){
    auto* surface=SDL_CreateRGBSurfaceWithFormat(0,w,h,32,SDL_PIXELFORMAT_ARGB8888);
    if(!surface)return false;
    auto* renderer=SDL_CreateSoftwareRenderer(surface);
    auto* texture=renderer?SDL_CreateTexture(renderer,SDL_PIXELFORMAT_ARGB8888,SDL_TEXTUREACCESS_STATIC,640,480):nullptr;
    const std::uint32_t colors[]={0xffff0000,0xff00ff00,0xff0000ff,0xffffff00};
    std::vector<std::uint32_t> pixels(640*480);
    for(int y=0;y<480;y++)for(int x=0;x<640;x++)pixels[y*640+x]=colors[(y>=240)*2+(x>=320)];
    auto dst=tube::duolite::destination(w,h,upper);
    SDL_Rect rect{dst.x,dst.y,dst.w,dst.h};
    bool ok=texture&&SDL_UpdateTexture(texture,nullptr,pixels.data(),640*4)==0&&
        SDL_RenderCopyEx(renderer,texture,nullptr,&rect,dst.angle,nullptr,SDL_FLIP_NONE)==0;
    if(ok){SDL_RenderPresent(renderer);
        for(int y:{120,360})for(int x:{160,480}){
            auto p=tube::duolite::cursor(x,y,w,h,upper&&w<h);
            auto* row=reinterpret_cast<std::uint32_t*>(static_cast<char*>(surface->pixels)+p.y*surface->pitch);
            ok=ok&&row[p.x]==colors[(y>=240)*2+(x>=320)];
        }
    }
    if(texture)SDL_DestroyTexture(texture);
    if(renderer)SDL_DestroyRenderer(renderer);
    SDL_FreeSurface(surface);
    return ok;
}
static int displaySelfTest(){
    if(SDL_Init(0)!=0)return 2;
    bool ok=geometryPixels(1080,1920,true)&&geometryPixels(1920,1080,true)&&geometryPixels(1280,960,false);
    SDL_Quit();
    std::puts(ok?"TUBE_DUOLITE_PIXELS_OK upper portrait/landscape and lower":"TUBE_DUOLITE_PIXELS_FAIL");
    return ok?0:1;
}
#endif
int main(int argc,char** argv){
#ifdef TUBE_DUOLITE
    if(argc==2&&std::string_view(argv[1])=="--duolite-test-display")return displaySelfTest();
#endif
    (void)argc;(void)argv;
    std::signal(SIGTERM,stopSignal);std::signal(SIGINT,stopSignal);std::signal(SIGHUP,stopSignal);
    if(geteuid()!=0)return 2;
    auto profile=tube::verifiedTrialProfile();if(!profile){std::fprintf(stderr,"Tube owner: verified profile unavailable\n");return 2;}
    return run(*profile);
}
