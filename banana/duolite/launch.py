#!/usr/bin/python3
"""Duo Lite standalone runtime: immutable rootfs, private worker, scoped display/audio."""
import fcntl
import grp
import os
from pathlib import Path
import pwd
import signal
import stat
import subprocess
import sys

RUN=Path("/run/banana")
SOURCE=Path("/usr/share/banana/tube-duolite-runtime")
POINT=RUN/"tube-runtime"
RECEIPT=RUN/"tube-runtime-qualified"
OWNER=Path("/usr/libexec/banana/tube-duolite/standalone-owner")
NODE=Path("/dev/dri/renderD128")
SYS=Path("/sys/class/drm/renderD128")

def dir_checked(p,uid=0):
    s=p.lstat()
    if not stat.S_ISDIR(s.st_mode) or s.st_uid!=uid or s.st_mode&0o022:
        raise ValueError("unsafe directory: "+str(p))

def exact_board():
    return Path("/etc/banana/board").read_text().strip()=="duolite"

def mount_id(p):
    fd=os.open(p,os.O_PATH|os.O_DIRECTORY|os.O_NOFOLLOW|os.O_CLOEXEC)
    try:
        s=os.fstat(fd)
        info=Path(f"/proc/self/fdinfo/{fd}").read_text().splitlines()
        ids=[int(x.split()[1]) for x in info if x.startswith("mnt_id:")]
        if len(ids)!=1:raise ValueError("runtime mount identity unavailable")
        return ids[0],s.st_dev,s.st_ino
    finally:
        os.close(fd)

def runtime_receipt(p):
    i,dev,_=mount_id(p)
    return f"TUBE1 {i} {os.major(dev)} {os.minor(dev)}\n"

def readonly(p):
    return bool(os.statvfs(p).f_flag & os.ST_RDONLY)

def same_backing(a,b):
    x,y=mount_id(a),mount_id(b)
    return x[1:]==y[1:] and x[0]!=y[0]

def regular_root(p, mode=0o755):
    s=p.lstat()
    return stat.S_ISREG(s.st_mode) and s.st_uid==0 and not s.st_mode&0o022 and bool(s.st_mode&mode)

def ensure_mount():
    dir_checked(SOURCE)
    if not readonly(SOURCE) or mount_id(SOURCE)[0]!=mount_id(Path("/"))[0]:
        raise ValueError("runtime must reside on immutable system rootfs")
    if not POINT.exists():POINT.mkdir(mode=0o755)
    dir_checked(POINT)
    if mount_id(POINT)[0]!=mount_id(RUN)[0]:
        if not same_backing(SOURCE,POINT) or not readonly(POINT):
            raise ValueError("unrelated runtime mount preserved")
    else:
        if any(POINT.iterdir()):raise ValueError("nonempty runtime mount point")
        subprocess.run(["/bin/mount","-o","bind",str(SOURCE),str(POINT)],check=True)
    if not same_backing(SOURCE,POINT) or not readonly(POINT):
        raise ValueError("runtime bind was not verified read-only")
    receipt=runtime_receipt(POINT)
    if RECEIPT.exists():
        if not regular_root(RECEIPT,0o600) or RECEIPT.read_text()!=receipt:
            raise ValueError("conflicting runtime receipt preserved")
    else:
        fd=os.open(RECEIPT,os.O_WRONLY|os.O_CREAT|os.O_EXCL|os.O_NOFOLLOW,0o600)
        with os.fdopen(fd,"w") as f:f.write(receipt)
    return receipt

def release_mount(receipt):
    if not receipt or not RECEIPT.exists():return
    if regular_root(RECEIPT,0o600) and RECEIPT.read_text()==receipt and same_backing(SOURCE,POINT):
        subprocess.run(["/bin/umount",str(POINT)],check=True)
        RECEIPT.unlink()
        POINT.rmdir()

def dedicated_user():
    u=pwd.getpwnam("banana-tube")
    g=grp.getgrnam("banana-tube")
    if u.pw_uid==0 or u.pw_gid==0 or u.pw_gid!=g.gr_gid or g.gr_mem:
        raise ValueError("isolated Tube account required")
    if any(x.pw_name!=u.pw_name and (x.pw_uid==u.pw_uid or x.pw_gid==u.pw_gid) for x in pwd.getpwall()):
        raise ValueError("Tube account identity conflicts")
    return u

def render_access(user):
    # No primary DRM, driver, ALSA mixer or other device changes. Only one
    # validated Qualcomm render node may be temporarily granted to this app.
    dir_checked(Path("/dev/dri"))
    s=NODE.lstat()
    if not stat.S_ISCHR(s.st_mode) or (os.major(s.st_rdev),os.minor(s.st_rdev))!=(226,128) or s.st_uid!=0:
        raise ValueError("unexpected GPU render node")
    if (SYS/"dev").read_text().strip()!="226:128":
        raise ValueError("unexpected GPU sysfs identity")
    driver=(SYS/"device/driver").resolve(strict=True).name
    if driver not in ("msm","msm_drm","msm-drm"):
        raise ValueError("unexpected GPU driver: "+driver)
    if s.st_mode&0o006==0o006:return None
    if s.st_gid==user.pw_gid and s.st_mode&0o060==0o060:return None
    if stat.S_IMODE(s.st_mode) not in (0o600,0o660):
        raise ValueError("unexpected existing render access")
    fd=os.open(NODE,os.O_PATH|os.O_NOFOLLOW|os.O_CLOEXEC)
    old=os.fstat(fd)
    if old.st_rdev!=s.st_rdev or old.st_ino!=s.st_ino:
        os.close(fd);raise ValueError("render node changed")
    ref=f"/proc/self/fd/{fd}"
    try:
        os.chown(ref,0,user.pw_gid)
        os.chmod(ref,0o660)
    except BaseException:
        os.chown(ref,old.st_uid,old.st_gid);os.chmod(ref,stat.S_IMODE(old.st_mode));os.close(fd);raise
    return fd,old

def release_render(access):
    if access is None:return
    fd,s=access
    ref=f"/proc/self/fd/{fd}"
    try:
        os.chown(ref,s.st_uid,s.st_gid)
        os.chmod(ref,stat.S_IMODE(s.st_mode))
    finally:os.close(fd)

def seed_library(user):
    base=Path("/data/banana")
    if Path("/run/banana/data-failed").exists() or not base.is_dir() or base.is_symlink():
        raise ValueError("data partition unavailable")
    p=base/"tube-library"
    if not p.exists():
        p.mkdir(mode=0o700)
        # FAT data is mounted permissive and does not support chown.
        # On POSIX data give only the new directory to the dedicated account.
        if not p.stat().st_mode&0o002:
            os.chown(p,user.pw_uid,user.pw_gid)
    if p.is_symlink() or not p.is_dir():raise ValueError("unsafe existing Tube library preserved")

def owner_env(cache,env):
    result={"PATH":"/usr/bin:/bin:/usr/sbin:/sbin","LANG":"C.UTF-8","TERM":"linux","HOME":str(cache),
            "XDG_CACHE_HOME":str(cache),"MESA_SHADER_CACHE_DIR":str(cache),"MESA_SHADER_CACHE_MAX_SIZE":"8M",
            "SDL_KMSDRM_FIRST":"DSI-1","BANANA_TOP":"DSI-1","BANANA_BOTTOM":"DP-1","BANANA_TOP_ROTATION":"270"}
    # On Duo the front-audio broker may already own the physical PCM. Use
    # precisely the existing firmware client route, never compete for it.
    if env.get("ALSA_CONFIG_PATH")=="/usr/share/banana/front-audio/client.conf" and env.get("PIPEWIRE_RUNTIME_DIR")=="/run/banana/front-audio":
        result.update(ALSA_CONFIG_PATH="/usr/share/banana/front-audio/client.conf",PIPEWIRE_RUNTIME_DIR="/run/banana/front-audio",PIPEWIRE_CONFIG_DIR="/usr/share/pipewire")
    return result

def main():
    if os.geteuid()!=0 or not exact_board():raise ValueError("Duo Lite only")
    dir_checked(RUN)
    with (RUN/"tube-duolite.lock").open("a") as lock:
        fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        user=dedicated_user()
        seed_library(user)
        cache=RUN/"tube-duolite-cache"
        if not cache.exists():cache.mkdir(mode=0o700)
        dir_checked(cache)
        receipt=None;access=None;child=None
        def stop(signum,frame):
            if child is not None and child.poll() is None:child.terminate()
        signal.signal(signal.SIGTERM,stop);signal.signal(signal.SIGINT,stop);signal.signal(signal.SIGHUP,stop)
        try:
            receipt=ensure_mount()
            access=render_access(user)
            if not regular_root(OWNER):raise ValueError("untrusted native owner")
            env=owner_env(cache,os.environ)
            print("Tube Duo standalone: audio route="+env.get("ALSA_CONFIG_PATH","system default"),flush=True)
            child=subprocess.Popen([str(OWNER)],env=env)
            return child.wait()
        finally:
            if child is not None and child.poll() is None:
                child.terminate()
                try:child.wait(timeout=2)
                except subprocess.TimeoutExpired:child.kill();child.wait()
            release_render(access)
            release_mount(receipt)
if __name__=="__main__":
    try:sys.exit(main())
    except (OSError,KeyError,ValueError,subprocess.SubprocessError) as e:
        print("Tube Duo: "+str(e),file=sys.stderr);sys.exit(1)