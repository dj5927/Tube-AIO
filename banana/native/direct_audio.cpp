// GPL-3.0-only. Decode a preselected authorized audio source into the
// owner-created private video PCM socket. No media lookup or alternate client.
#include "audio_client.hpp"
#include "wpe_audio_scope.hpp"
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <string>
#include <vector>
#include <poll.h>
#include <sys/prctl.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <signal.h>
extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libswresample/swresample.h>
#include <libavutil/time.h>
}
namespace {
int connectPrivate(const std::string& path){
    sockaddr_un addr{};addr.sun_family=AF_UNIX;
    if(path.empty()||path[0]!='/'||path.size()>=sizeof(addr.sun_path))return -EINVAL;
    struct stat s{};
    if(lstat(path.c_str(),&s)<0||!S_ISSOCK(s.st_mode)||s.st_uid!=0||
       s.st_gid!=getegid()||(s.st_mode&0777)!=0660)return -EACCES;
    std::memcpy(addr.sun_path,path.c_str(),path.size()+1);
    int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0);
    if(fd<0)return -errno;
    if(connect(fd,reinterpret_cast<sockaddr*>(&addr),sizeof(addr))<0){int e=errno;close(fd);return -e;}
    ucred peer{};socklen_t n=sizeof(peer);
    if(getsockopt(fd,SOL_SOCKET,SO_PEERCRED,&peer,&n)<0||peer.uid!=0){close(fd);return -EACCES;}
    return fd;
}
bool allowedSource(const std::string& url,const char* runtime){
    if(url.empty()||url.size()>16384||url.find_first_of("\r\n\t ")!=std::string::npos)return false;
#ifdef TUBE_FIXTURE
    const std::string prefix=std::string(runtime)+"/";
    if(url.rfind(prefix,0)!=0||url.substr(prefix.size()).find('/')!=std::string::npos)return false;
    struct stat s{};
    return lstat(url.c_str(),&s)==0&&S_ISREG(s.st_mode)&&s.st_uid==geteuid()&&(s.st_mode&0777)==0600;
#else
    (void)runtime;
    if(url.rfind("https://",0)!=0)return false;
    const auto stop=url.find_first_of("/?#",8);
    if(stop==std::string::npos||url[stop]!='/'||url.find('#')!=std::string::npos)return false;
    const std::string host=url.substr(8,stop-8),suffix=".googlevideo.com";
    if(host.size()<=suffix.size()||host.compare(host.size()-suffix.size(),suffix.size(),suffix))return false;
    return std::all_of(host.begin(),host.end(),[](unsigned char c){return
        (c>='a'&&c<='z')||(c>='A'&&c<='Z')||(c>='0'&&c<='9')||c=='-'||c=='.';});
#endif
}
static double now(){return av_gettime_relative()/1000000.;}
struct Clock {
    double position=0,stamp=0;
    int gain=100;
    bool running=false;
    double target()const{return position+(running?std::max(0.,now()-stamp):0.);}
    void pollCommands(int delay){
        pollfd p{0,POLLIN,0};
        while(poll(&p,1,delay)>0){
            if(!(p.revents&POLLIN)){if(p.revents&(POLLHUP|POLLERR|POLLNVAL))std::exit(0);break;}
            char line[160];int run=0,used=0;
            if(!fgets(line,sizeof line,stdin))std::exit(0);
            if(sscanf(line,"%lf %d %d %lf%n",&position,&run,&gain,&stamp,&used)!=4||
               !std::isfinite(position)||position<0||position>86400||gain<0||gain>100||
               !(run==0||run==1)||!std::isfinite(stamp)||stamp>now()+.5||
               (line[used]!='\n'&&line[used]!='\r'&&line[used]!='\0'))std::exit(2);
            running=run!=0;delay=0;
        }
        if(now()-stamp>2.)running=false;
    }
};
bool flush(tube::AudioClient& out,int fd){
    auto stop=now()+.16;
    do{
        if(out.flush())return true;
        if(!out.good())return false;
        pollfd p{fd,short(POLLIN|POLLOUT),0};
        if(poll(&p,1,5)<0&&errno!=EINTR)return false;
    }while(now()<stop);
    return false;
}
struct Deadline{
    int64_t until=0;
    static int interrupted(void* data){
        const auto d=static_cast<Deadline*>(data);
        return d->until&&av_gettime_relative()>d->until;
    }
    void start(int seconds){until=av_gettime_relative()+int64_t(seconds)*1000000;}
};
}
int main(){
    // A disconnected TLS peer should surface as an I/O error.
    signal(SIGPIPE,SIG_IGN);
    if(!getuid()||geteuid()==0)return 2;
    const char* run=getenv("XDG_RUNTIME_DIR"),*config=getenv("ALSA_CONFIG_PATH");
    if(!run||!config)return 7;
    const auto path=tube::videoAudioSandboxPath(run,config,geteuid(),getegid());
    if(!path)return 7;
    if(prctl(PR_SET_PDEATHSIG,SIGTERM)<0||getppid()==1)return 2;
    setbuf(stdin,nullptr);setbuf(stdout,nullptr);
    av_log_set_level(AV_LOG_QUIET); // never disclose signed source URLs
    char raw[16400];
    if(!fgets(raw,sizeof raw,stdin)||!strchr(raw,'\n'))return 3;
    raw[strcspn(raw,"\r\n")]=0;
    const std::string url(raw);
    if(!allowedSource(url,run))return 3;
    std::ifstream file(config);std::string line;
    unsigned long long generation=0;
    while(std::getline(file,line)){
        auto pos=line.find(" generation ");
        if(pos!=std::string::npos)sscanf(line.c_str()+pos," generation %llu",&generation);
    }
    if(!generation)return 7;
    AVDictionary* opts=nullptr;
#ifndef TUBE_FIXTURE
    av_dict_set(&opts,"protocol_whitelist","https,tls,tcp",0);
    av_dict_set(&opts,"tls_verify","1",0);
    av_dict_set(&opts,"ca_file","/etc/ssl/certs/ca-certificates.crt",0);
    av_dict_set(&opts,"max_redirects","0",0);
#else
    av_dict_set(&opts,"protocol_whitelist","file",0);
#endif
    av_dict_set(&opts,"rw_timeout","8000000",0);
    auto* f=avformat_alloc_context();
    if(!f)return 4;
    Deadline deadline;
    f->interrupt_callback={Deadline::interrupted,&deadline};
    deadline.start(10);
    if(avformat_open_input(&f,url.c_str(),av_find_input_format("mov"),&opts)<0){av_dict_free(&opts);return 4;}
    av_dict_free(&opts);
    int idx=av_find_best_stream(f,AVMEDIA_TYPE_AUDIO,-1,-1,nullptr,0);
    if(idx<0)return 5;
    auto* st=f->streams[idx];
    const auto* codec=avcodec_find_decoder(st->codecpar->codec_id);
    auto* dc=avcodec_alloc_context3(codec);
    if(dc)dc->thread_count=1;
    if(!codec||!dc||avcodec_parameters_to_context(dc,st->codecpar)<0||avcodec_open2(dc,codec,nullptr)<0)return 6;
    auto* pkt=av_packet_alloc();auto* frame=av_frame_alloc();
    if(!pkt||!frame)return 6;
    SwrContext* sw=nullptr;
    AVChannelLayout input{};
    int rate=0,format=-1;
    std::vector<int16_t> samples;
    AVChannelLayout stereo=AV_CHANNEL_LAYOUT_STEREO;
    int fd=connectPrivate(*path);
    if(fd<0)return 7;
    tube::AudioClient out(fd,generation);
    // A successful connect is not proof that the owner accepted this peer.
    // The paced broker emits its first cumulative credit after acceptance.
    pollfd accepted{fd,POLLIN,0};
    if(poll(&accepted,1,1200)<=0||!(accepted.revents&POLLIN)||!out.refresh())return 7;
    puts("ready");
    Clock c;
    double cursor=0;
    bool active=false,eof=false,first=true;
    const auto origin=st->start_time==AV_NOPTS_VALUE?int64_t(0):st->start_time;
    const double timebase=av_q2d(st->time_base);
    if(!(timebase>0))return 5;
    for(;;){
        c.pollCommands(0);
        if(!c.running){
            if(active){if(!flush(out,fd))return 8;active=false;}
            c.pollCommands(60);continue;
        }
        active=true;
        const double target=c.target();
        if(target-cursor>1.2||cursor-target>.6){
            deadline.start(8);
            if(av_seek_frame(f,idx,origin+int64_t(target/timebase),AVSEEK_FLAG_BACKWARD)<0)return 9;
            avcodec_flush_buffers(dc);swr_free(&sw);
            if(!flush(out,fd))return 8;
            cursor=target;eof=false;
        }
        if(cursor>target+.11){c.pollCommands(12);continue;}
        if(eof){c.pollCommands(100);continue;}
        deadline.start(8);
        int ret=av_read_frame(f,pkt);
        if(ret==AVERROR_EOF){eof=true;ret=avcodec_send_packet(dc,nullptr);}
        else{
            if(ret<0)return 10;
            if(pkt->stream_index!=idx){av_packet_unref(pkt);continue;}
            ret=avcodec_send_packet(dc,pkt);av_packet_unref(pkt);
        }
        if(ret<0&&ret!=AVERROR_EOF)return 11;
        while((ret=avcodec_receive_frame(dc,frame))==0){
            if(frame->sample_rate<=0||frame->nb_samples<0||frame->ch_layout.nb_channels<=0)return 12;
            if(!av_channel_layout_check(&frame->ch_layout)||!frame->extended_data||
               av_get_bytes_per_sample((AVSampleFormat)frame->format)<=0)return 12;
            int planes=av_sample_fmt_is_planar((AVSampleFormat)frame->format)?frame->ch_layout.nb_channels:1;
            for(int i=0;i<planes;++i)if(!frame->extended_data[i])return 12;
            if(sw&&(rate!=frame->sample_rate||format!=frame->format||
                    av_channel_layout_compare(&input,&frame->ch_layout)))swr_free(&sw);
            if(!sw){
                av_channel_layout_uninit(&input);
                if(av_channel_layout_copy(&input,&frame->ch_layout)<0)return 12;
                rate=frame->sample_rate;format=frame->format;
            }
            if(!sw&&(swr_alloc_set_opts2(&sw,&stereo,AV_SAMPLE_FMT_S16,48000,&frame->ch_layout,
                (AVSampleFormat)frame->format,frame->sample_rate,0,nullptr)<0||swr_init(sw)<0))return 12;
            auto count=av_rescale_rnd(swr_get_delay(sw,frame->sample_rate)+frame->nb_samples,48000,frame->sample_rate,AV_ROUND_UP);
            if(count<=0||count>16384)return 12;
            samples.resize(static_cast<size_t>(count)*2);uint8_t* data=reinterpret_cast<uint8_t*>(samples.data());
            int n=swr_convert(sw,&data,static_cast<int>(count),(const uint8_t**)frame->extended_data,frame->nb_samples);
            if(n<0)return 12;
            if(frame->best_effort_timestamp!=AV_NOPTS_VALUE)cursor=(frame->best_effort_timestamp-origin)*timebase;
            cursor+=n/48000.;
            if(cursor<c.target()-.13)continue;
            if(c.gain!=100)for(int i=0;i<n*2;++i)samples[i]=static_cast<int16_t>(int(samples[i])*c.gain/100);
            for(int i=0;i<n;){
                c.pollCommands(0);if(!c.running||c.target()-cursor>1.2||cursor-c.target()>.6)break;
                auto w=out.write(samples.data()+2*i,n-i);
                if(!w){if(!out.good())return 13;pollfd wait{fd,POLLIN,0};poll(&wait,1,5);continue;}
                if(first){puts("pcm");first=false;}
                i+=static_cast<int>(w);
            }
        }
        if(ret!=AVERROR(EAGAIN)&&ret!=AVERROR_EOF)return 11;
    }
}
