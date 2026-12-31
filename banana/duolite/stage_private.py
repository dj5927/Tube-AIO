#!/usr/bin/env python3
"""Reproduce the baseline CPU-compatibility audit only; not a usable release stage."""
import argparse,hashlib,json,os,shutil,stat,subprocess,tarfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
BASE_SHA="f83f029f19d755a52efabb16e4ab3f7fb782cd51581c6bdce22c4fc386d85e0b"
RUNTIME_SHA="0062c658022d0ff965cc591825cf5c60bf5c26f1f065f5db5dab6a5a85a1bbc5"
HELPER_SHA="dd7fe6f93c6944732bcd63a3f5587277d7b1570df710c5e1564628808c1bdc9f"
STEM="banana-duolite-rgds-0.8.0.42-beta86.update"
HELPERS={"usr/bin/bwrap","usr/bin/setpriv","usr/bin/xdg-dbus-proxy","usr/lib/libcap-ng.so.0","usr/lib/libcap.so.2"}
UID=2200
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def pinned(p,sha):
    if not p.is_file() or p.is_symlink() or digest(p)!=sha:raise ValueError("input pin mismatch "+str(p))
def copy_new(source,dst,mode=None):
    if dst.exists() or dst.is_symlink():raise ValueError("existing file preserved "+str(dst))
    dst.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(source,dst)
    dst.chmod(mode if mode is not None else stat.S_IMODE(source.stat().st_mode))
def append_line(p,line):
    content=p.read_text()
    if not content.endswith("\n"):raise ValueError("unexpected text file format")
    p.write_text(content+line+"\n")
def account(root):
    p=root/"etc/passwd";g=root/"etc/group"
    for f in (p,g):
        for item in f.read_text().splitlines():
            a=item.split(":")
            if a[0]=="banana-tube" or len(a)>2 and a[2]==str(UID):raise ValueError("account conflict")
    append_line(p,f"banana-tube:x:{UID}:{UID}:Tube isolated worker:/var/empty:/bin/false")
    append_line(g,f"banana-tube:x:{UID}:")
    shadow=root/"etc/shadow"
    if shadow.exists():
        if any(x.startswith("banana-tube:") for x in shadow.read_text().splitlines()):raise ValueError("shadow conflict")
        append_line(shadow,"banana-tube:!:20000:0:99999:7:::")
def stage(work,baseline,runtime,helpers,owner):
    if os.geteuid()!=0:raise ValueError("staging requires root; never run on handheld")
    pinned(baseline,BASE_SHA);pinned(runtime,RUNTIME_SHA);pinned(helpers,HELPER_SHA)
    work=work.resolve()
    if not work.is_dir():raise ValueError("fresh test workspace required")
    ota=work/"ota"/STEM
    root=work/"root";oldruntime=work/"runtime"
    if not ota.is_dir() or not root.is_dir() or not oldruntime.is_dir():raise ValueError("extract the pinned local inputs into the specified test workspace")
    with (ota/"sha256sums").open() as f:
        for line in f:
            h,n=line.strip().split(None,1);n=n.lstrip("*")
            pinned(ota/n,h)
    if (root/"etc/banana/board").read_text().strip()!="duolite" or (root/"etc/banana/version").read_text().strip()!="0.8.0.42-beta86":raise ValueError("wrong board or baseline")
    trial=root/"etc/banana/tube-duolite-trial"
    if trial.exists():raise ValueError("already staged; preserve the prior candidate")
    # All new helper paths are absent on Beta86; no original lib overwritten.
    with tarfile.open(helpers) as tf:
        if {m.name for m in tf}!=HELPERS:raise ValueError("unexpected helpers")
        for m in tf.getmembers():
            if not m.isfile():raise ValueError("not regular helper")
            dest=root/m.name
            if dest.exists() or dest.is_symlink():raise ValueError("unexpected helper already installed")
            with tf.extractfile(m) as src,dest.open("xb") as out:shutil.copyfileobj(src,out)
            dest.chmod(0o755)
    account(root)
    # Bind mount this immutable directory at the original compiled WPE prefix.
    dest=root/"usr/share/banana/tube-duolite-runtime"
    if dest.exists():raise ValueError("existing runtime preserved")
    shutil.copytree(oldruntime,dest,symlinks=True)
    css=dest/"app/web/style.css"
    with css.open("ab") as f:f.write(b"\n"+(HERE/"wide-top.css").read_bytes().replace(b"\r\n",b"\n")+b"\n")
    libexec=root/"usr/libexec/banana/tube-duolite"
    copy_new(owner,libexec/"standalone-owner",0o755)
    copy_new(HERE/"launch.py",libexec/"launch.py",0o644)
    copy_new(HERE/"register-app.sh",libexec/"register-app",0o755)
    # Existing games, launcher binary and OTA policies remain unchanged.
    rc=root/"etc/init.d/rcS"
    raw=rc.read_bytes()
    needle=b"/usr/libexec/banana/data-layout\n"
    if raw.count(needle)!=1:raise ValueError("missing exact data-layout hook")
    rc.write_bytes(raw.replace(needle,needle+b"/usr/libexec/banana/tube-duolite/register-app >> /run/banana/tube-duolite-register.log 2>&1 || :\n"))
    manifest={"baseline_sha256":BASE_SHA,"rgds_runtime_sha256":RUNTIME_SHA,"helper_sha256":HELPER_SHA,
        "source":"424ae7b","native_owner_sha256":digest(owner),"style_sha256":digest(css),
        "private_test_only":True,"in_game":False,"cpu_qualified":False,"original_ui_sha256":digest(root/"usr/bin/banana-ui"),
        "boot_image_sha256":digest(ota/"Image")}
    trial.write_text(json.dumps(manifest,indent=2)+"\n")
    print(json.dumps(manifest,indent=2),flush=True)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for n in ("work","baseline","runtime","helpers","owner"):p.add_argument("--"+n,type=Path,required=True)
    a=p.parse_args()
    stage(a.work,a.baseline,a.runtime,a.helpers,a.owner)