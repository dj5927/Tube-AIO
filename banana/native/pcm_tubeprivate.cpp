// External ALSA PCM module candidate. GPL-3.0-only.
// Loaded only by a dedicated process-scoped ALSA config with private owner
// endpoint. No device selection, capture, remote network or global config.
#include "alsa_client.hpp"
#include <sys/stat.h>
#include <sys/un.h>
#include <cstring>
namespace {
int connectPrivate(const char* path){
    sockaddr_un addr{};addr.sun_family=AF_UNIX;
    if(!path||path[0]!='/'||std::strlen(path)>=sizeof(addr.sun_path))return -EINVAL;
    struct stat s{};
    if(lstat(path,&s)<0||!S_ISSOCK(s.st_mode)||(s.st_mode&S_IWOTH)||
       (s.st_uid!=0&&s.st_uid!=geteuid()))return -EACCES;
    std::memcpy(addr.sun_path,path,std::strlen(path)+1);
    int fd=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC|SOCK_NONBLOCK,0);
    if(fd<0)return -errno;
    if(connect(fd,reinterpret_cast<sockaddr*>(&addr),sizeof(addr))<0){int e=errno;close(fd);return -e;}
    ucred peer{};socklen_t n=sizeof(peer);
    if(getsockopt(fd,SOL_SOCKET,SO_PEERCRED,&peer,&n)<0||peer.uid!=s.st_uid){close(fd);return -EACCES;}
    return fd;
}
}
extern "C" {
SND_PCM_PLUGIN_DEFINE_FUNC(tubeprivate){
    (void)name;(void)root;(void)mode;
    if(stream!=SND_PCM_STREAM_PLAYBACK)return -EINVAL;
    const char* path=nullptr;long generation=0;snd_config_iterator_t i,next;
    snd_config_for_each(i,next,conf){
        snd_config_t* v=snd_config_iterator_entry(i);const char* key=nullptr;
        if(snd_config_get_id(v,&key)<0||!key)return -EINVAL;
        if(!std::strcmp(key,"type")||!std::strcmp(key,"comment")||!std::strcmp(key,"hint"))continue;
        if(!std::strcmp(key,"socket")){if(snd_config_get_string(v,&path)<0)return -EINVAL;continue;}
        if(!std::strcmp(key,"generation")){if(snd_config_get_integer(v,&generation)<0)return -EINVAL;continue;}
        return -EINVAL;
    }
    if(!path||generation<=0)return -EINVAL;
    int fd=connectPrivate(path);if(fd<0)return fd;
    int r=tube::AlsaClient::create(pcmp,fd,static_cast<std::uint64_t>(generation),true);
    if(r<0)close(fd);
    return r;
}
SND_PCM_PLUGIN_SYMBOL(tubeprivate);
}
