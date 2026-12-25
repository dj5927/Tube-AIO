// One-device audio broker data plane candidate. GPL-3.0-only.
// No music, media lookup, recording or device open here. Only received PCM.
#pragma once
#include "mix_bus.hpp"
#include <cerrno>
#include <cstring>
#include <sys/socket.h>
#include <unistd.h>

namespace tube {
constexpr std::size_t audioPeriod=240; // 5 ms @ 48 kHz, stereo S16LE
struct PcmPacket {
    std::uint64_t generation=0;
    std::uint32_t frames=0,reserved=0;
    std::array<std::int16_t,audioPeriod*2> samples{};
};
constexpr std::size_t pcmHeader=offsetof(PcmPacket,samples);
enum class AudioSource { game,video };
enum class AudioReceive { none,packet,closed,invalid,full };
class AudioBroker {
    MixBus<4096,audioPeriod> bus_;
    int game_=-1,video_=-1;
    std::uint64_t generation_=0;
public:
    AudioBroker(int gameFd,int videoFd,std::uint64_t generation):game_(gameFd),video_(videoFd),generation_(generation){}
    bool policyGain(int gamePercent,int videoPercent){if(gamePercent<0||gamePercent>100||videoPercent<0||videoPercent>100)return false;bus_.setGains({gamePercent,videoPercent});return true;}
    // Source identity is the separate private owner-supplied endpoint, not a
    // field controllable by the producer. No client may set the gain pair.
    AudioReceive receive(AudioSource source){
        PcmPacket p{};
        int fd=source==AudioSource::game?game_:video_;
        auto n=recv(fd,&p,sizeof(p),MSG_DONTWAIT|MSG_TRUNC);
        if(n<0)return errno==EAGAIN||errno==EWOULDBLOCK||errno==EINTR?AudioReceive::none:AudioReceive::closed;
        if(n==0)return AudioReceive::closed;
        if(n<static_cast<ssize_t>(pcmHeader)||p.generation!=generation_||!generation_||p.reserved||!p.frames||p.frames>audioPeriod||
            static_cast<std::size_t>(n)!=pcmHeader+p.frames*2*sizeof(std::int16_t))return AudioReceive::invalid;
        auto count=source==AudioSource::game?bus_.writeGame(p.samples.data(),p.frames):bus_.writeVideo(p.samples.data(),p.frames);
        return count==p.frames?AudioReceive::packet:AudioReceive::full;
    }
    // Bounded work per tick, never block the UI waiting for an audio client.
    // Return false on invalid/closed input; supervisor decides which stream to
    // detach and restores the normal game device without dropping save data.
    bool drain(AudioSource source,unsigned limit=4){
        for(unsigned i=0;i<limit;++i){
            auto r=receive(source);
            if(r==AudioReceive::none)return true;
            if(r==AudioReceive::closed||r==AudioReceive::invalid)return false;
            if(r==AudioReceive::full)return true;
        }
        return true;
    }
    void mix(std::int16_t* dst,std::size_t frames){bus_.pump(dst,frames,480);}
    uint32_t gameDropped()const{return bus_.gameDropped();}
    uint32_t videoDropped()const{return bus_.videoDropped();}
    uint32_t gameMissing()const{return bus_.gameMissing();}
    uint32_t videoMissing()const{return bus_.videoMissing();}
};
inline bool sendPcm(int fd,std::uint64_t gen,const std::int16_t* samples,std::size_t frames){
    if(!gen||!samples||!frames||frames>audioPeriod)return false;
    PcmPacket p{};p.generation=gen;p.frames=static_cast<std::uint32_t>(frames);
    std::memcpy(p.samples.data(),samples,frames*2*sizeof(std::int16_t));
    auto bytes=pcmHeader+frames*2*sizeof(std::int16_t);
    return send(fd,&p,bytes,MSG_DONTWAIT|MSG_NOSIGNAL)==static_cast<ssize_t>(bytes);
}
}
