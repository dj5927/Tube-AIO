#!/usr/bin/env python3
"""Construct a private target-stage candidate from a verified SDK (no publishing).
Original target/SDK stays untouched. Strip only copies; remove only build RPATHs.
"""
from __future__ import annotations
import argparse, json, re, shutil, subprocess
from pathlib import Path
from qualify_runtime_closure import PREFIX,digest,info

def destination(rel):
    if rel.startswith(PREFIX+"/"):return Path("runtime")/rel[len(PREFIX)+1:]
    if rel.startswith("app/bin/"):return Path(rel)
    if rel.startswith(("usr/lib/gstreamer-1.0/","usr/lib/gio/modules/")):return Path("runtime")/rel[4:]
    if rel.startswith("usr/libexec/gstreamer-1.0/"):return Path("runtime")/rel[4:]
    if rel.startswith(("usr/lib/","lib/")):return Path("runtime/lib")/Path(rel).name
    raise ValueError("unqualified runtime destination "+rel)

def versions(p):
    text=subprocess.check_output(["readelf","--version-info",str(p)],text=True)
    return sorted(set(re.findall(r"Name:\s+([A-Za-z0-9_.+-]+)",text)))

def clean_rpath(paths,target):
    # Only remove paths in this exact known SDK's build/host trees. Never
    # silently clean an unrelated path or skip a library with missing ABI.
    allowed=(str(target.parent/"build")+"/",str(target.parent/"host")+"/")
    kept=[]
    for group in paths:
        for entry in group.split(":"):
            if not entry:raise ValueError("empty runtime path")
            if entry.startswith(allowed):continue
            if entry.startswith(("$ORIGIN","${ORIGIN}","/run/banana/tube-runtime/")) or entry in ("/lib","/usr/lib"):
                kept.append(entry)
            else:raise ValueError("unexpected runtime path "+entry)
    return kept

def stage(target,host,report,out,strip,patchelf):
    root=target.resolve(strict=True)
    if report["unresolved"]:raise ValueError("unresolved dependencies")
    if out.exists():raise ValueError("stage must be new")
    out.mkdir(mode=0o700,parents=True)
    files={}; aliases={}; helpers={}
    original={}
    for rel,entry in report["entries"].items():
        src=host if entry["source"]=="exact linked app" else root/entry["source"]
        src=src.resolve(strict=True)
        if src!=host and not src.is_relative_to(root):raise ValueError("source escapes verified SDK")
        if digest(src)!=entry["sha256"]:raise ValueError("source hash drift "+rel)
        if entry["role"]=="firmware sandbox helper":
            helpers[rel]={"sha256":entry["sha256"],"size":entry["size"]};continue
        dest=destination(rel)
        canonical=dest if rel.startswith("app/") else dest.parent/src.name
        if canonical in original and original[canonical]!=src:raise ValueError("collision "+str(canonical))
        original[canonical]=src
        if dest!=canonical:
            if dest in aliases and aliases[dest]!=canonical:raise ValueError("alias collision")
            aliases[dest]=canonical
    for dest,src in sorted(original.items(),key=lambda row:str(row[0])):
        p=out/dest;p.parent.mkdir(parents=True,exist_ok=True)
        before_needed,before_path=info(src);before_versions=versions(src)
        shutil.copy2(src,p)
        wanted=clean_rpath(before_path,root)
        if before_path and wanted!=[x for group in before_path for x in group.split(":")]:
            if wanted:subprocess.check_call([patchelf,"--set-rpath",":".join(wanted),str(p)])
            else:subprocess.check_call([patchelf,"--remove-rpath",str(p)])
        subprocess.check_call([strip,"--strip-unneeded",str(p)])
        after_needed,after_path=info(p)
        if before_needed!=after_needed or before_versions!=versions(p):raise ValueError("ELF ABI changed "+str(dest))
        if clean_rpath(after_path,root)!=[x for group in after_path for x in group.split(":")]:raise ValueError("build RPATH remains")
        files[str(dest)]={"original_sha256":digest(src),"staged_sha256":digest(p),"size":p.stat().st_size,"needed":after_needed,"runpath":after_path}
    for alias,canonical in sorted(aliases.items(),key=lambda row:str(row[0])):
        if alias in original:raise ValueError("alias overwrites real file")
        p=out/alias;p.parent.mkdir(parents=True,exist_ok=True);p.symlink_to(canonical.name)
    # WPE's configured share dir and helper assets must follow its fixed
    # private runtime prefix; no host/user data is included.
    share=root/PREFIX/"share"
    if share.is_dir():
        for src in share.rglob("*"):
            if src.is_symlink():raise ValueError("unexpected WPE share symlink")
            if src.is_file():
                dest=Path("runtime/share")/src.relative_to(share);p=out/dest;p.parent.mkdir(parents=True,exist_ok=True)
                shutil.copy2(src,p);files[str(dest)]={"original_sha256":digest(src),"staged_sha256":digest(p),"size":p.stat().st_size}
    return {"scope":"private staged target copies only; no root install, mount, distro or device execution",
            "staged_bytes":sum(row["size"] for row in files.values()),"files":files,"aliases":{str(k):str(v) for k,v in aliases.items()},
            "required_firmware_helpers":helpers,"device_system_abi":report["device_system_abi"],"distribution_ready":False}

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--target",type=Path,required=True);p.add_argument("--host",type=Path,required=True)
    p.add_argument("--report",type=Path,required=True);p.add_argument("--out",type=Path,required=True);p.add_argument("--strip",required=True);p.add_argument("--patchelf",required=True)
    a=p.parse_args()
    print(json.dumps(stage(a.target,a.host.resolve(strict=True),json.loads(a.report.read_text()),a.out,a.strip,a.patchelf),indent=2,sort_keys=True))
