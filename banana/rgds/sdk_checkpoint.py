#!/usr/bin/env python3
"""Witness the pinned Buildroot target-only SDK and bounded checkpoint roster.
Buildroot staging-finalize creates a compatibility link; target package builds
need only HOST_DIR/GNU_TARGET_NAME/sysroot. Never create or archive that link.
"""
from pathlib import Path, PurePosixPath
import argparse, json, subprocess, tarfile

MACHINE="aarch64-buildroot-linux-gnu"
STAGING="host/"+MACHINE+"/sysroot"
COMPILER="host/bin/aarch64-linux-g++"
ROOTS=("metadata/runtime/host","metadata/runtime/target","metadata/runtime/legal-info","evidence")
KEYS={"HOST_DIR","STAGING_DIR","STAGING_SUBDIR","GNU_TARGET_NAME","TARGET_DIR"}

def require(ok,msg):
    if not ok: raise ValueError(msg)

def ordinary_dir(path):
    require(path.is_dir() and not path.is_symlink() and path.resolve(strict=True)==path.absolute(),
            "missing/noncanonical SDK directory: "+str(path))

def exact_member(name):
    require(name and not name.startswith("/") and all(x not in ("",".","..") for x in name.split("/")),
            "unsafe archive path")
    require(any(name==r or name.startswith(r+"/") for r in ROOTS),"unexpected checkpoint archive path: "+name)
    return name

def validate_tar(archive):
    """Inspect the same hash-checked tar before extraction; never extract here."""
    proc=subprocess.Popen(["zstd","-dc","--",str(archive)],stdout=subprocess.PIPE)
    entries={}; links=[]
    try:
        with tarfile.open(fileobj=proc.stdout,mode="r|") as tf:
            for m in tf:
                name=exact_member(m.name)
                require(name not in entries,"duplicate checkpoint archive member")
                require(m.isdir() or m.isfile() or m.issym() or m.islnk(),"unsupported archive member")
                kind="directory" if m.isdir() else "file" if m.isfile() else "symlink" if m.issym() else "hardlink"
                entries[name]=kind
                if m.islnk():links.append((name,exact_member(m.linkname)))
        # tarfile may stop at its end marker; drain remaining decompressed padding
        # so zstd's exit status also verifies the complete compressed stream.
        while proc.stdout.read(1024*1024):pass
        require(proc.wait()==0,"invalid SDK checkpoint compression")
        require(all(entries.get(root)=="directory" for root in ROOTS),"incomplete checkpoint root roster")
        require(entries.get("metadata/runtime/"+STAGING)=="directory","checkpoint missing canonical sysroot")
        require(entries.get("metadata/runtime/"+COMPILER) in ("file","symlink","hardlink"),"checkpoint missing compiler")
        require(entries.get("evidence/sdk-layout.json")=="file","checkpoint lacks SDK witness")
        for name in entries:
            for parent in PurePosixPath(name).parents:
                if str(parent) in entries: require(entries[str(parent)]=="directory","archive member descends through non-directory")
        for name,target in links:
            require(entries.get(target)=="file","hardlink target is not archived ordinary file")
        return len(entries)
    finally:
        if proc.stdout:proc.stdout.close()
        if proc.poll() is None: proc.kill();proc.wait()

def compiler_value(cxx,option):
    return subprocess.check_output([str(cxx),option],text=True,timeout=15).strip()

def inspect(out, variables=None):
    out=out.absolute()
    ordinary_dir(out);host=out/"host";stage=out/STAGING;cxx=out/COMPILER
    for path in (host,host/MACHINE,stage,out/"target",out/"legal-info"):
        ordinary_dir(path)
    require(cxx.is_file() and cxx.resolve(strict=True).is_relative_to(host),"missing or foreign exact compiler wrapper")
    machine=compiler_value(cxx,"-dumpmachine")
    printed=Path(compiler_value(cxx,"-print-sysroot"))
    require(machine==MACHINE and printed.is_absolute() and printed.resolve(strict=True)==stage,
            "actual compiler machine/sysroot mismatch")
    if variables is not None:
        values={}
        for line in variables.read_text().splitlines():
            k, sep, value=line.partition("=")
            if sep and k in KEYS:
                require(k not in values,"duplicate Buildroot SDK variable")
                values[k]=value
        expected={"HOST_DIR":str(host),"STAGING_DIR":str(stage),"STAGING_SUBDIR":MACHINE+"/sysroot",
                  "GNU_TARGET_NAME":MACHINE,"TARGET_DIR":str(out/"target")}
        require(values==expected,"pinned Buildroot SDK variable mismatch")
    # Canonical staged headers and pkgconfig directory belong to the SDK;
    # normal layout verifier and actual app compiler prove the closure later.
    required=(stage/"usr/include",stage/"usr/lib/pkgconfig")
    for path in required:
        ordinary_dir(path)
    # Actual run 51800398462 installed WPE pc in ordinary usr/lib/pkgconfig
    # even with LIB_INSTALL_DIR relocated. Do not require a false private pc path.
    pc=stage/"usr/lib/pkgconfig/wpe-webkit-2.0.pc"
    require(pc.is_file() and not pc.is_symlink(),"missing exact staged WPE pkgconfig")
    return {"schema":"rgds-wpe-target-sdk-v1","machine":machine,"compiler":COMPILER,"sysroot":STAGING}

if __name__=="__main__":
    ap=argparse.ArgumentParser(description=__doc__)
    sub=ap.add_subparsers(dest="action",required=True)
    for name in ("record","verify"):
        p=sub.add_parser(name);p.add_argument("--out",type=Path,required=True);p.add_argument("--receipt",type=Path,required=True)
        if name=="record":p.add_argument("--variables",type=Path,required=True)
    p=sub.add_parser("archive");p.add_argument("archive",type=Path)
    a=ap.parse_args()
    if a.action=="archive":print("SDK_CHECKPOINT_MEMBER_COUNT",validate_tar(a.archive))
    else:
        current=inspect(a.out,getattr(a,"variables",None))
        if a.action=="record":a.receipt.write_text(json.dumps(current,sort_keys=True,indent=2)+"\n")
        else:require(json.loads(a.receipt.read_text())==current,"SDK checkpoint compiler/layout witness differs")
        print("RGDS_CANONICAL_STAGING",current["sysroot"],current["machine"])
