#pragma once
// Exact, owner-created private video PCM endpoint for the WPE sandbox.
// GPL-3.0-only. Never exposes the game endpoint or another system path.
#include <optional>
#include <string>
#include <sys/stat.h>
#include <unistd.h>
namespace tube {
inline std::optional<std::string> videoAudioSandboxPath(const std::string& runtime,
                                                         const std::string& config,
                                                         uid_t uid,gid_t gid){
    const std::string prefix="/run/banana/tube-session-",suffix="/app";
    if(!uid||!gid||runtime.size()!=prefix.size()+6+suffix.size()||
       runtime.compare(0,prefix.size(),prefix)||runtime.compare(runtime.size()-suffix.size(),suffix.size(),suffix)||
       config!=runtime+"/tube-video.conf")return {};
    for(unsigned char c:runtime.substr(prefix.size(),6)){
        if(!((c>='A'&&c<='Z')||(c>='a'&&c<='z')||(c>='0'&&c<='9')))return {};
    }
    const auto base=runtime.substr(0,runtime.size()-suffix.size()),video=base+"/video",socket=video+"/video.sock";
    struct stat s{};
    const auto check=[&](const std::string& path,mode_t type,uid_t owner,gid_t group,mode_t mode,bool groupRequired){
        return lstat(path.c_str(),&s)==0&&(s.st_mode&S_IFMT)==type&&s.st_uid==owner&&
               (!groupRequired||s.st_gid==group)&&(s.st_mode&07777)==mode;
    };
    // The firmware's supervisor uses exact modes on all session directories.
    // The root-owned ancestor and video directory prevent path substitution.
    if(lstat("/run/banana",&s)<0||!S_ISDIR(s.st_mode)||s.st_uid!=0||(s.st_mode&0022)||
       !check(base,S_IFDIR,0,0,0711,false)||
       !check(runtime,S_IFDIR,uid,gid,0700,true)||
       !check(config,S_IFREG,uid,gid,0600,true)||
       !check(video,S_IFDIR,0,gid,0710,true)||
       !check(socket,S_IFSOCK,0,gid,0660,true))return {};
    return socket;
}
}
