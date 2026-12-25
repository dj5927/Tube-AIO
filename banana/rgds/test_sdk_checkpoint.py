#!/usr/bin/env python3
"""Synthetic SDK checkpoint roundtrip (no host or target binary build)."""
from pathlib import Path
import io, json, subprocess, tarfile, tempfile
import sdk_checkpoint as S

def reject(name,fn):
    try:fn()
    except (ValueError,OSError,subprocess.SubprocessError,tarfile.TarError):
        print("PASS reject",name)
    else:raise AssertionError(name)

with tempfile.TemporaryDirectory() as tmp:
    root=Path(tmp)/"build";out=root/"metadata/runtime";stage=out/S.STAGING;cxx=out/S.COMPILER
    for p in (stage/"usr/include",stage/"usr/lib/pkgconfig",cxx.parent,out/"target",out/"legal-info",root/"evidence"):
        p.mkdir(parents=True,exist_ok=True)
    (stage/"usr/lib/pkgconfig/wpe-webkit-2.0.pc").write_text("prefix=/usr\n")
    # A relocatable mock wrapper returns the exact current canonical SDK.
    cxx.write_text('#!/bin/sh\ncase "$1" in\n-dumpmachine) echo aarch64-buildroot-linux-gnu;;\n-print-sysroot) printf "%s/aarch64-buildroot-linux-gnu/sysroot\\n" "$(dirname "$(dirname "$0")")";;\n*) exit 1;;\nesac\n')
    cxx.chmod(0o755)
    vars=root/"evidence/sdk-build-variables.txt"
    values={"HOST_DIR":str(out/"host"),"STAGING_DIR":str(stage),"STAGING_SUBDIR":S.MACHINE+"/sysroot","GNU_TARGET_NAME":S.MACHINE,"TARGET_DIR":str(out/"target")}
    vars.write_text("".join(k+"="+v+"\n" for k,v in values.items()))
    receipt=root/"evidence/sdk-layout.json"
    receipt.write_text(json.dumps(S.inspect(out,vars)))
    assert not (out/"staging").exists()
    print("PASS package-only canonical SDK, no staging link")
    good=Path(tmp)/"sdk.tar.zst"
    subprocess.run(["tar","--zstd","-cf",str(good),"-C",str(root),*S.ROOTS],check=True)
    assert S.validate_tar(good)>4
    dest=Path(tmp)/"different-work";dest.mkdir()
    subprocess.run(["tar","--zstd","--no-same-owner","-xf",str(good),"-C",str(dest)],check=True)
    assert S.inspect(dest/"metadata/runtime")==json.loads((dest/"evidence/sdk-layout.json").read_text())
    print("PASS checkpoint tar and relocated canonical compiler sysroot")
    saved=vars.read_text();vars.write_text(saved.replace(str(stage),str(out/"staging")))
    reject("wrong Buildroot metadata",lambda:S.inspect(out,vars));vars.write_text(saved)
    vars.write_text(saved+"GNU_TARGET_NAME="+S.MACHINE+"\n");reject("duplicate Buildroot variable",lambda:S.inspect(out,vars));vars.write_text(saved)
    orig=cxx.read_text();cxx.write_text(orig.replace("echo aarch64-buildroot-linux-gnu","echo x86_64-linux-gnu"))
    reject("wrong compiler machine",lambda:S.inspect(out));cxx.write_text(orig)
    cxx.write_text(orig.replace("aarch64-buildroot-linux-gnu/sysroot","foreign/sysroot"))
    reject("wrong compiler sysroot",lambda:S.inspect(out));cxx.write_text(orig)
    pc=stage/"usr/lib/pkgconfig/wpe-webkit-2.0.pc";pc.unlink()
    reject("missing actual WPE pkgconfig",lambda:S.inspect(out));pc.write_text("prefix=/usr\n")
    # GNU tar's supported link forms are retained, but a subsequent member
    # cannot escape via an ancestor link or an outside hardlink.
    foreign=out/"host/bin/foreign"
    foreign.symlink_to("/nonexistent-sdk-link")
    linkarchive=Path(tmp)/"link.tar.zst"
    subprocess.run(["tar","--zstd","-cf",str(linkarchive),"-C",str(root),*S.ROOTS],check=True)
    assert S.validate_tar(linkarchive)>4
    print("PASS harmless SDK symlink archived without following")
    def bad(name,entries):
        raw=Path(tmp)/(name+".tar")
        with tarfile.open(raw,"w") as tf:
            for path,kind,target in entries:
                m=tarfile.TarInfo(path)
                if kind=="dir":m.type=tarfile.DIRTYPE;tf.addfile(m)
                elif kind=="symlink":m.type=tarfile.SYMTYPE;m.linkname=target;tf.addfile(m)
                elif kind=="hardlink":m.type=tarfile.LNKTYPE;m.linkname=target;tf.addfile(m)
                else:m.size=1;tf.addfile(m,io.BytesIO(b"x"))
        z=raw.with_suffix(".tar.zst")
        subprocess.run(["zstd","-q","-f",str(raw),"-o",str(z)],check=True)
        reject(name,lambda:S.validate_tar(z))
    essential=[(x,"dir","") for x in S.ROOTS]+[("metadata/runtime/"+S.STAGING,"dir",""),("metadata/runtime/"+S.COMPILER,"file",""),("evidence/sdk-layout.json","file","")]
    bad("missing-root",essential[1:])
    bad("missing-sysroot",[x for x in essential if x[0]!="metadata/runtime/"+S.STAGING])
    bad("outside-roster",essential+[("metadata/runtime/staging","dir","")])
    bad("traversal",essential+[("metadata/runtime/host/../../escape","file","")])
    bad("absolute-member",essential+[("/tmp/escape","file","")])
    bad("duplicate-member",essential+[essential[-1]])
    bad("symlink-ancestor",essential+[("metadata/runtime/host/link","symlink","/tmp"),("metadata/runtime/host/link/escape","file","")])
    bad("hardlink-escape",essential+[("metadata/runtime/host/escape","hardlink","/tmp/outside")])
    bad("hardlink-unarchived",essential+[("metadata/runtime/host/escape","hardlink","metadata/runtime/host/absent")])
print("PASS SDK canonical checkpoint fixtures")
