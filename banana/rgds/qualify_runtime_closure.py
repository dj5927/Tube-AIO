#!/usr/bin/env python3
"""Read-only exact target ELF closure report. Not an installer or distribution.
GPU/system ABI libraries remain device requirements, never system replacements.
"""
from __future__ import annotations
import argparse, hashlib, json, os, re, subprocess
from pathlib import Path

BASE_SYSTEM = re.compile(r"^(?:ld-linux-aarch64.*|lib(?:c|m|dl|rt|pthread|resolv|util|gcc_s|atomic|stdc\+\+|EGL|GLESv1_CM|GLESv2|gbm|drm|Mali|mali|vulkan)\.so(?:\..*)?)$")
PREFIX="run/banana/tube-runtime"
LIBDIRS=(PREFIX+"/lib","usr/lib","lib")
ROOT_DIRS=(PREFIX+"/lib",PREFIX+"/libexec","usr/lib/gstreamer-1.0","usr/lib/gio/modules","usr/libexec/gstreamer-1.0")
HELPERS=("usr/bin/bwrap","usr/bin/xdg-dbus-proxy")
NEEDED=re.compile(r"\(NEEDED\).*?\[(.*?)\]")
RUNPATH=re.compile(r"\((?:RPATH|RUNPATH)\).*?\[(.*?)\]")

def resolved(root:Path, relative:Path):
    # Resolve target-local symlinks, treating absolute links as target paths.
    current=relative
    for _ in range(24):
        parts=list(current.parts)
        if not parts or current.is_absolute() or ".." in parts:raise ValueError("unsafe target path")
        changed=False
        for i in range(1,len(parts)+1):
            p=root.joinpath(*parts[:i])
            if p.is_symlink():
                link=Path(os.readlink(p))
                candidate=Path(*link.parts[1:],*parts[i:]) if link.is_absolute() else Path(*parts[:i-1],link,*parts[i:])
                normalized=Path(os.path.normpath(candidate))
                if normalized.is_absolute() or ".." in normalized.parts:raise ValueError("symlink escapes target")
                current=normalized;changed=True;break
        if not changed:
            p=root/current
            if not p.is_file():return None
            if not p.resolve(strict=True).is_relative_to(root):raise ValueError("target path escaped")
            return p
    raise ValueError("cyclic target symlink")

def is_elf(p):
    try:
        with p.open("rb") as stream:return stream.read(4)==b"\x7fELF"
    except OSError:return False

def info(p):
    data=subprocess.check_output(["readelf","-h","-d",str(p)],text=True)
    if not re.search(r"Machine:\s+AArch64",data):raise ValueError("non-AArch64 ELF "+p.name)
    return NEEDED.findall(data),RUNPATH.findall(data)

def digest(p):
    with p.open("rb") as stream:return hashlib.file_digest(stream,"sha256").hexdigest()

def closure(target:Path,host:Path):
    root=target.resolve(strict=True)
    entries={}; base={}; unresolved={}; bad_rpaths={}; queued=[(host,"app/bin/tube-rgds-wpe","exact linked app")]
    for name in ROOT_DIRS:
        d=root/name
        if not d.is_dir():raise ValueError("missing required runtime directory "+name)
        # Buildroot package directories are known; only ELF entries are closure roots.
        for candidate in sorted(d.rglob("*")):
            if candidate.is_dir():continue
            relative=candidate.relative_to(root);p=resolved(root,relative)
            if p and is_elf(p):queued.append((p,str(relative),"runtime root"))
    for name in HELPERS:
        p=resolved(root,Path(name))
        if p is None or not is_elf(p):raise ValueError("missing sandbox helper "+name)
        queued.append((p,name,"firmware sandbox helper"))
    while queued:
        p,relative,role=queued.pop(0)
        if relative in entries:continue
        libs,paths=info(p)
        if any("/home/runner" in r or "/metadata/runtime/host" in r for r in paths):
            bad_rpaths[relative]=paths
        entries[relative]={"source":str(p.relative_to(root)) if p.is_relative_to(root) else "exact linked app","role":role,"size":p.stat().st_size,"sha256":digest(p),"needed":libs,"runpath":paths}
        for lib in libs:
            if not re.fullmatch(r"[A-Za-z0-9_+.-]+",lib) or "/" in lib:raise ValueError("invalid SONAME")
            if BASE_SYSTEM.fullmatch(lib):
                base.setdefault(lib,set()).add(relative);continue
            located=None
            for directory in LIBDIRS:
                candidate=Path(directory)/lib
                f=resolved(root,candidate)
                if f:
                    if not is_elf(f):raise ValueError("not ELF "+str(candidate))
                    located=(f,str(candidate),"private dependency");break
            if located:queued.append(located)
            else:unresolved.setdefault(lib,set()).add(relative)
    return {"scope":"read-only target dependency report; no runtime mount, firmware or binary release",
            "elf_count":len(entries),"elf_bytes":sum(e["size"] for e in entries.values()),
            "entries":entries,"device_system_abi":{k:sorted(v) for k,v in sorted(base.items())},
            "unresolved":{k:sorted(v) for k,v in sorted(unresolved.items())},
            "nonportable_rpaths":bad_rpaths,
            "runtime_path":"/"+PREFIX,
            "distribution_ready":False}

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--target",type=Path,required=True);p.add_argument("--host",type=Path,required=True);p.add_argument("--for-private-stage",action="store_true")
    args=p.parse_args();report=closure(args.target,args.host.resolve(strict=True))
    print(json.dumps(report,indent=2,sort_keys=True))
    if report["unresolved"] or report["nonportable_rpaths"] and not args.for_private_stage:raise SystemExit("target closure requires dependency/RPATH corrections; full JSON report retained")
