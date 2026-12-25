#include "../native/audio_service_worker.hpp"
#include "../native/audio_client.hpp"
#ifdef TUBE_ALSA_NULL
#include "../native/alsa_sink.hpp"
#endif
#include <cassert>
#include <cstdio>
#include <cstdlib>
using namespace tube;
#ifndef TUBE_ALSA_NULL
struct Sink{
    int open(const std::string& p){return p=="null"?0:-1;}
    int write(const int16_t*,size_t n){return n==audioPeriod?0:-1;}
    void close(){}
};
#else
using Sink=AlsaSink;
#endif
int connectAt(const std::string& p){
    int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0);assert(fd>=0);
    sockaddr_un a{};a.sun_family=AF_UNIX;std::memcpy(a.sun_path,p.c_str(),p.size()+1);
    assert(connect(fd,reinterpret_cast<sockaddr*>(&a),sizeof(a))==0);return fd;
}
template<class F> void waitFor(F check){
    auto end=std::chrono::steady_clock::now()+std::chrono::seconds(2);
    while(!check()){
        assert(std::chrono::steady_clock::now()<end);
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }
}
int main(){
    char tmp[]="/tmp/tube-worker-XXXXXX";assert(mkdtemp(tmp));std::string dir=tmp,gp=dir+"/game",vp=dir+"/video";
    AudioServiceWorker<Sink> worker(71,72);
    assert(worker.start({gp,geteuid(),getegid()},{vp,geteuid(),getegid()},"null"));
    assert(worker.state()==AudioWorkerState::waiting);
    assert(!worker.start({gp,geteuid(),getegid()},{vp,geteuid(),getegid()},"null"));
    auto gameFd=connectAt(gp);AudioClient game(gameFd,71);
    std::array<int16_t,2*audioPeriod> samples{};samples.fill(1000);
    assert(game.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{return worker.state()==AudioWorkerState::playing;});
    waitFor([&]{assert(game.refresh());return game.outstanding()==0;});
    assert(worker.videoSession(72));int vfd=connectAt(vp);AudioClient video(vfd,72);
    worker.gains({50,50});assert(video.write(samples.data(),audioPeriod)==audioPeriod);
    assert(game.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{assert(video.refresh());return video.outstanding()==0;});
    assert(worker.videoSession(0));close(vfd);assert(!worker.videoSession(72));
    assert(game.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{assert(game.refresh());return game.outstanding()==0;});
    // Closing PCM (e.g. game menu or device re-open) is not process exit.
    assert(worker.videoSession(73));int continuationFd=connectAt(vp);AudioClient continuation(continuationFd,73);
    assert(continuation.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{assert(continuation.refresh());return continuation.outstanding()==0;});
    close(gameFd);waitFor([&]{return worker.state()==AudioWorkerState::waiting;});
    assert(continuation.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{assert(continuation.refresh());return continuation.outstanding()==0;});
    assert(access(gp.c_str(),F_OK)==0&&access(vp.c_str(),F_OK)==0);
    auto newGameFd=connectAt(gp);AudioClient newGame(newGameFd,71);
    assert(newGame.write(samples.data(),audioPeriod)==audioPeriod);
    waitFor([&]{return worker.state()==AudioWorkerState::playing;});
    waitFor([&]{assert(newGame.refresh());return newGame.outstanding()==0;});
    close(continuationFd);close(newGameFd);worker.stop();assert(worker.state()==AudioWorkerState::stopped);assert(access(gp.c_str(),F_OK)<0&&access(vp.c_str(),F_OK)<0);
    AudioServiceWorker<Sink> stopped(81,82);
    assert(stopped.start({gp,geteuid(),getegid()},{vp,geteuid(),getegid()},"null"));
    stopped.stop();assert(stopped.state()==AudioWorkerState::stopped);
    assert(access(gp.c_str(),F_OK)<0&&access(vp.c_str(),F_OK)<0);assert(rmdir(dir.c_str())==0);
    std::puts("TUBE_AUDIO_WORKER_OK paced owner, pre-game ready, late video, game PCM reconnect, independent credits, stop and cleanup");
}
