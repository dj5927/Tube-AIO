#!/usr/bin/env python3
"""Stage the rebuilt ARMv8-A runtime; fail closed on CPU / ABI mismatch."""
import argparse,json,os,shutil,stat,subprocess,sys,tarfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"rgds"))
from qualify_runtime_closure import closure,resolved
from stage_runtime import stage as stage_elfs
from qualify_image import inventory
from stage_private import BASE_SHA,STEM,UID,digest,pinned,copy_new,account
def call(args,**kw):
    return subprocess.run([str(x) for x in args],check=True,**kw)
def qualify(root,runtime,owner):
    q=["qemu-aarch64","-cpu","cortex-a53","-L",str(root)]
    system="/lib:/usr/lib"
    private="/usr/share/banana/tube-duolite-runtime/lib:"+system
    ld=root/"lib/ld-linux-aarch64.so.1"
    for path,libs,args,expected in [
       (owner,system,["--duolite-test-display"],0),
       (root/"usr/bin/bwrap",system,["--version"],0),
       (root/"usr/bin/setpriv",system,["--version"],0),
       (root/"usr/bin/xdg-dbus-proxy",system,["--version"],0),
       (runtime/"app/bin/tube-rgds-wpe",private,["--invalid"],2),
       (runtime/"app/bin/tube-direct-audio",private,[],2),
       (runtime/"metadata/jre/bin/java",private,["-Xint","-version"],0)]:
        p=subprocess.run(q+["-E","LD_LIBRARY_PATH="+libs,str(path)]+args,capture_output=True,text=True,timeout=90)
        if p.returncode!=expected:raise ValueError(f"Cortex-A53 execution failed {path.name} {p.returncode} {p.stderr[-1200:]}")
        print("Cortex-A53 startup",path.name,"PASS",flush=True)
    for r in ["libexec/wpe-webkit-2.0/WPEWebProcess","libexec/wpe-webkit-2.0/WPENetworkProcess","libexec/gstreamer-1.0/gst-plugin-scanner"]:
        p=subprocess.run(q+["-E","LD_LIBRARY_PATH="+private,str(ld),"--list",str(runtime/r)],capture_output=True,text=True,timeout=30)
        if p.returncode or "not found" in p.stdout+p.stderr:raise ValueError("worker loader closure failed "+r)
    print("Cortex-A53 worker loader closure PASS",flush=True)
def main():
    p=argparse.ArgumentParser()
    for n in ("build","baseline","rgds-runtime-tree","owner","work"):p.add_argument("--"+n,type=Path,required=True)
    a=p.parse_args()
    b=a.build.resolve();root=a.work.resolve()/"root";work=a.work.resolve()
    if work.exists():raise ValueError("use a fresh scratch staging directory")
    if os.geteuid()!=0:raise ValueError("root local staging only")
    config=(b/".config").read_text()
    for flag in ("BR2_cortex_a53=y","BR2_PACKAGE_WPEWEBKIT=y","BR2_PACKAGE_WPEWEBKIT_SANDBOX=y","BR2_PACKAGE_WPEWEBKIT_MULTIMEDIA=y"):
        if flag not in config.splitlines():raise ValueError("unsafe or incorrect runtime config: "+flag)
    if "BR2_cortex_a55=y" in config.splitlines():raise ValueError("A55 runtime not allowed")
    target=b/"target";wpe=b/"tube-duolite-wpe";audio=b/"tube-duolite-direct-audio"
    if not all(x.is_file() for x in (wpe,audio)):raise ValueError("generic build incomplete")
    base=a.rgds_runtime_tree.resolve()
    pinned(a.baseline,BASE_SHA);work.mkdir(parents=True)
    ota=work/"ota";ota.mkdir()
    # Only the exact public local, digest-pinned OTA is extracted.
    with tarfile.open(a.baseline) as tf:
        for m in tf.getmembers():
            parts=Path(m.name).parts
            if Path(m.name).is_absolute() or len(parts)>2 or parts[0]!=STEM or ".." in parts or not (m.isdir() or m.isfile()):raise ValueError("unexpected OTA entry")
        tf.extractall(ota,filter="data")
    ota=ota/STEM
    for line in (ota/"sha256sums").read_text().splitlines():
        h,n=line.split(None,1);pinned(ota/n.lstrip("*"),h)
    call(["unsquashfs","-no-progress","-processors","4","-d",root,ota/"rootfs.squashfs"])
    if (root/"etc/banana/board").read_text().strip()!="duolite" or (root/"etc/banana/version").read_text().strip()!="0.8.0.42-beta86":raise ValueError("wrong target")
    pc=b/"host/bin/pkg-config";cxx=b/"host/bin/aarch64-linux-g++";strip=b/"host/bin/aarch64-linux-strip"
    report=closure(target,wpe)
    (work/"runtime-closure.json").write_text(json.dumps(report,indent=2)+"\n")
    if report["unresolved"]:raise ValueError("unresolved generic runtime dependencies")
    staged=work/"generic-elf-stage"
    stage_elfs(target,wpe,report,staged,str(strip),shutil.which("patchelf") or "patchelf")
    runtime=root/"usr/share/banana/tube-duolite-runtime"
    shutil.copytree(staged/"runtime",runtime,symlinks=True)
    shutil.copytree(base/"app",runtime/"app",ignore=shutil.ignore_patterns("bin"))
    shutil.copytree(base/"metadata",runtime/"metadata",symlinks=True)
    shutil.copytree(base/"notice",runtime/"notice",symlinks=True)
    (runtime/"app/bin").mkdir()
    copy_new(staged/"app/bin/tube-rgds-wpe",runtime/"app/bin/tube-rgds-wpe",0o755)
    copy_new(audio,runtime/"app/bin/tube-direct-audio",0o755)
    call([strip,"--strip-unneeded",runtime/"app/bin/tube-direct-audio"])
    # ALSA module is compiled with the new generic toolchain, never copied from RGDS.
    mod=runtime/"lib/alsa-lib/libasound_module_pcm_tubeprivate.so";mod.parent.mkdir(exist_ok=True)
    flags=subprocess.check_output([str(pc),"--cflags","--libs","alsa"],text=True).split()
    call([cxx,"-std=c++17","-march=armv8-a","-O2","-Wall","-Wextra","-fPIC","-DPIC","-shared",
          HERE.parent/"native/pcm_tubeprivate.cpp",*flags,"-o",mod])
    call([strip,"--strip-unneeded",mod])
    # Explicitly preserve the original .54 web and playback logic; only top CSS differs.
    with (runtime/"app/web/style.css").open("ab") as f:f.write(b"\n"+(HERE/"wide-top.css").read_bytes()+b"\n")
    # Only missing helpers/libraries in the immutable target; never replace GPU/system libc.
    for name in ("usr/bin/bwrap","usr/bin/setpriv","usr/bin/xdg-dbus-proxy","usr/lib/libcap-ng.so.0","usr/lib/libcap.so.2"):
        src=resolved(target,Path(name))
        if not src:raise ValueError("generic target helper missing "+name)
        copy_new(src,root/name,0o755)
    account(root)
    libexec=root/"usr/libexec/banana/tube-duolite"
    owner=libexec/"standalone-owner";copy_new(a.owner,owner,0o755)
    copy_new(HERE/"launch.py",libexec/"launch.py",0o644)
    copy_new(HERE/"register-app.sh",libexec/"register-app",0o755)
    rc=root/"etc/init.d/rcS";raw=rc.read_bytes();needle=b"/usr/libexec/banana/data-layout\n"
    if raw.count(needle)!=1:raise ValueError("missing data hook")
    rc.write_bytes(raw.replace(needle,needle+b"/usr/libexec/banana/tube-duolite/register-app >> /run/banana/tube-duolite-register.log 2>&1 || :\n"))
    qualify(root,runtime,owner)
    inv=inventory(runtime);(runtime/"runtime-manifest.json").write_text(json.dumps(inv,indent=2,sort_keys=True)+"\n")
    # Separate final qualification is required for actual local media decode.
    manifest={"baseline_sha256":BASE_SHA,"native_owner_sha256":digest(owner),
        "runtime_manifest_sha256":digest(runtime/"runtime-manifest.json"),"source_config_sha256":digest(b/".config"),
        "cpu_startup_qualified":True,"cpu_qualified":False,"private_test_only":True,"in_game":False,
        "original_ui_sha256":digest(root/"usr/bin/banana-ui"),"boot_image_sha256":digest(ota/"Image")}
    (root/"etc/banana/tube-duolite-trial").write_text(json.dumps(manifest,indent=2)+"\n")
    print("GENERIC STAGING AND CPU STARTUP PASS. Run synthetic media checks before setting cpu_qualified.",flush=True)
if __name__=="__main__":main()