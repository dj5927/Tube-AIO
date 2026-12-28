#!/usr/bin/env python3
"""Assemble/verify an SD squashfs candidate in the private hosted workspace.
No mount, device access or published runtime file. Evidence only.
"""
from __future__ import annotations
import argparse, hashlib, json, os, shutil, stat, subprocess
from pathlib import Path
from qualify_runtime_closure import digest

APP=("preview.py","session.py","library_store.py","metadata_api.py","metadata_public.py","host_control.py",
     "web/index.html","web/style.css","web/app.js","web/hangul.js","rgds/runtime-env.sh","rgds/standalone-launch.sh","rgds/lower-launch.sh","rgds/dual-launch.sh")
def verified_copy(src,dest):
    if src.is_symlink() or not src.is_file():raise ValueError("invalid source "+str(src))
    dest.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dest)
    if digest(src)!=digest(dest):raise ValueError("copy hash mismatch")

def normalize_runtime_permissions(root):
    """Immutable runtime is read/executable by banana-tube, never writable."""
    root = root.resolve(strict=True)
    for p in [root, *sorted(root.rglob("*"))]:
        st = p.lstat()
        if stat.S_ISLNK(st.st_mode):
            continue  # inventory verifies alias containment without following it
        if stat.S_ISDIR(st.st_mode):
            p.chmod(0o755)
        elif stat.S_ISREG(st.st_mode):
            if st.st_mode & 0o6000:
                raise ValueError("privileged file " + str(p))
            p.chmod(0o755 if st.st_mode & 0o111 else 0o644)
        else:
            raise ValueError("special file " + str(p))


def inventory(root):
    files={};aliases={};directories={};root=root.resolve(strict=True)
    for p in [root,*sorted(root.rglob("*"))]:
        name=p.relative_to(root).as_posix()
        st=p.lstat()
        mode=stat.S_IMODE(st.st_mode)
        if stat.S_ISLNK(st.st_mode):
            target=os.readlink(p)
            if Path(target).is_absolute() or not p.resolve(strict=True).is_relative_to(root):
                raise ValueError("alias escapes private runtime "+name)
            aliases[name]=target
        elif stat.S_ISREG(st.st_mode):
            if mode not in (0o644,0o755):raise ValueError("wrong runtime file mode "+name)
            files[name]={"sha256":digest(p),"bytes":st.st_size,"mode":mode}
        elif stat.S_ISDIR(st.st_mode):
            if mode!=0o755:raise ValueError("wrong runtime directory mode "+name)
            directories[name]=mode
        else:raise ValueError("special file "+name)
    return {"files":files,"aliases":aliases,"directories":directories}

def assemble(repo,work,out):
    stage=work/"private-runtime-stage";root=stage/"runtime";app=root/"app"
    if app.exists():raise ValueError("fresh runtime stage required")
    verified_copy(stage/"app/bin/tube-rgds-wpe",app/"bin/tube-rgds-wpe")
    for name in APP:verified_copy(repo/"banana"/name,app/name)
    (app/"rgds/standalone-launch.sh").chmod(0o755)
    (app/"rgds/lower-launch.sh").chmod(0o755)
    (app/"rgds/dual-launch.sh").chmod(0o755)
    # The WPE launcher uses the fixed runtime prefix, with app config/data
    # still external to the read-only image. No root scripts inside the app.
    for req in ("libexec/wpe-webkit-2.0/WPEWebProcess","libexec/wpe-webkit-2.0/WPENetworkProcess",
                "lib/gio/modules/libgioopenssl.so","libexec/gstreamer-1.0/gst-plugin-scanner"):
        if not (root/req).is_file():raise ValueError("missing verified runtime "+req)
    notice=root/"notice"
    verified_copy(repo/"LICENSE",notice/"Tube-AIO-LICENSE")
    verified_copy(work/"evidence/glib-networking-COPYING",notice/"glib-networking-COPYING")
    legal=out/"legal-info/licenses"
    # Licenses are actual files from the verified target-build receipt.
    for p in legal.rglob("*"):
        if p.is_symlink():raise ValueError("unexpected symlink in legal notices")
        if p.is_file():verified_copy(p,notice/"target-licenses"/p.relative_to(legal))
    for name in ("manifest.csv","source-verified.json","metadata.json","wpe-layout-source.mk","legal-warnings.txt"):
        f=work/"evidence"/name
        if f.is_file():verified_copy(f,notice/name)
    readme="Private RG DS SD-runtime qualification candidate.\nSources/patches: dj5927/Tube-AIO banana-linux, exact Buildroot/RG DS pins in metadata.json.\nNo runtime binary distribution until corresponding source/notice obligations and physical verification are complete. Device system libraries, sandbox and CA support remain firmware requirements.\n"
    (notice/"README.txt").write_text(readme,encoding="utf-8")
    normalize_runtime_permissions(root)
    witness=inventory(root)
    manifest=root/"runtime-manifest.json"
    manifest.write_text(json.dumps(witness,sort_keys=True,indent=2))
    manifest.chmod(0o644)
    # .42 root uses Zstd squashfs. This immutable file keeps symlinks and
    # executable bits on exFAT SD without copying 200MiB into tmpfs/RAM.
    image=work/"tube-rgds-runtime-candidate.squashfs"
    if image.exists():raise ValueError("fresh image path required")
    subprocess.check_call(["mksquashfs",str(root),str(image),"-noappend","-all-root","-no-xattrs","-comp","zstd","-processors","2","-no-progress"])
    verify=work/"image-verify"
    if verify.exists():raise ValueError("fresh verify path required")
    subprocess.check_call(["unsquashfs","-no-progress","-processors","2","-d",str(verify),str(image)])
    if inventory(root)!=inventory(verify):raise ValueError("squashfs extraction differs from staged runtime")
    return {"format":"squashfs/zstd","image_sha256":digest(image),"image_bytes":image.stat().st_size,
            "files":len(witness["files"]),"aliases":len(witness["aliases"]),
            "source_commit":subprocess.check_output(["git","-C",str(repo),"rev-parse","HEAD"],text=True).strip(),
            "scope":"private hosted image qualification only; no binary uploaded, mount, firmware or physical test",
            "distribution_ready":False}

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--repo",type=Path,required=True);p.add_argument("--work",type=Path,required=True);p.add_argument("--out",type=Path,required=True)
    args=p.parse_args()
    receipt=assemble(args.repo.resolve(strict=True),args.work.resolve(strict=True),args.out.resolve(strict=True))
    (args.work/"evidence/runtime-image-receipt.json").write_text(json.dumps(receipt,indent=2))
    print("TUBE_RGDS_SQUASHFS_CANDIDATE_OK",json.dumps(receipt))
