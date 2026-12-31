#!/usr/bin/env python3
"""Compose only a new disposable SD image. Never write to a block device."""
import argparse, gzip, hashlib, json, os, shutil, subprocess, uuid
from pathlib import Path
from stage_private import digest,STEM,pinned
PARTS=((32768,524288),(557056,2097152),(2654208,2097152))
SIZE=((PARTS[2][0]+PARTS[2][1]+33+7)//8*8)*512
BOOT_SHA="09ed4df1078ae43f0624dff7f48dba322218bb0bf8f3e2d98ca745790fb93a59"
def call(*a):subprocess.run([str(x) for x in a],check=True)
def region_hash(path,start,bytes):
    with path.open("rb") as f:
        f.seek(start)
        h=hashlib.sha256()
        while bytes:
            b=f.read(min(bytes,1024*1024))
            if not b:raise ValueError("short partition read")
            bytes-=len(b);h.update(b)
        return h.hexdigest()
def compose(work,out,bootconf):
    work=work.resolve();out=out.resolve()
    if os.geteuid()!=0 or not work.is_dir() or not out.is_dir():raise ValueError("local root build workspace and output directory required")
    root=work/"root";old=work/"ota"/STEM
    trial=json.loads((root/"etc/banana/tube-duolite-trial").read_text())
    if not trial.get("private_test_only") or trial.get("in_game") or not trial.get("cpu_qualified"):raise ValueError("an ARMv8-A-qualified runtime is required before composing a boot image")
    s=work/"tube-private-rootfs.squashfs";boot=work/"tube-private-boot.fat";raw=work/"tube-private-test.img"
    final=out/"BananaOS-DuoLite-Beta86-TubeAIO-PRIVATE-TEST.img.gz"
    for p in (s,boot,raw,final):
        if p.exists() or p.is_symlink():raise FileExistsError(p)
    pinned(old/"Image",BOOT_SHA)
    call("mksquashfs",root,s,"-comp","zstd","-b","262144","-Xcompression-level","15","-processors","4","-noappend","-no-progress")
    if s.stat().st_size>PARTS[1][1]*512:raise ValueError("candidate root exceeds 1 GiB")
    ids=[str(uuid.uuid4()) for _ in PARTS]
    with boot.open("xb") as f:f.truncate(PARTS[0][1]*512)
    call("mkfs.vfat","-a","-F","16","-S","512","-s","8","-R","8","-r","512","-n","BANANA-BOOT",boot)
    for n in ("::/dtbs","::/dtbs/qcom","::/loader","::/loader/entries"):call("mmd","-i",boot,n)
    conf=work/"tube-private-banana.conf"
    text=bootconf.read_text()
    if text.count("@DUO_ROOT_A@")!=1 or "rootfstype=squashfs ro" not in text:raise ValueError("unexpected verified boot config")
    conf.write_text(text.replace("@DUO_ROOT_A@",ids[1]))
    dtb=old/"sm6125-retroid-pocket-duo-lite.dtb"
    for p,n in ((old/"Image","::/Image"),(dtb,"::/dtbs/qcom/sm6125-retroid-pocket-duo-lite.dtb"),(conf,"::/loader/entries/banana.conf")):call("mcopy","-i",boot,p,n)
    with raw.open("xb") as f:f.truncate(SIZE)
    args=["sgdisk","--clear","--set-alignment=1"]
    for i,(start,n) in enumerate(PARTS,1):
        args += [f"--new={i}:{start}:{start+n-1}",f"--typecode={i}:"+("0700" if i==1 else "8300"),f"--change-name={i}:"+("boot" if i==1 else "banana-root-a" if i==2 else "banana-root-b"),f"--partition-guid={i}:{ids[i-1]}"]
    call(*args,"--attributes=1:set:2","--attributes=1:set:63",raw)
    # Keep original Beta86 root in B. The default boot entry targets A.
    payloads=(boot,s,old/"rootfs.squashfs")
    with raw.open("r+b") as f:
        for (start,n),p in zip(PARTS,payloads):
            if p.stat().st_size>n*512:raise ValueError("partition overflow")
            f.seek(start*512)
            with p.open("rb") as i:shutil.copyfileobj(i,f)
        f.flush();os.fsync(f.fileno())
    call("sgdisk","--verify",raw)
    for (start,n),p in zip(PARTS,payloads):
        if region_hash(raw,start*512,p.stat().st_size)!=digest(p):raise ValueError("partition readback mismatch "+p.name)
    check=work/"boot-readback";check.mkdir()
    for p,n in ((old/"Image","::/Image"),(dtb,"::/dtbs/qcom/sm6125-retroid-pocket-duo-lite.dtb"),(conf,"::/loader/entries/banana.conf")):
        f=check/p.name;call("mcopy","-i",boot,n,f)
        if digest(f)!=digest(p):raise ValueError("boot asset mismatch")
    print("READBACK PASS A candidate / B exact original / FAT16 boot",flush=True)
    with final.open("xb") as f:subprocess.run(["gzip","-1","-c",str(raw)],stdout=f,check=True)
    with gzip.open(final,"rb") as f:
        h=hashlib.sha256()
        for b in iter(lambda:f.read(1024*1024),b""):h.update(b)
    if h.hexdigest()!=digest(raw):raise ValueError("compressed image verification failed")
    result={"private_test_only":True,"physical_boot_verified":False,"in_game":False,"baseline_sha256":trial["baseline_sha256"],
        "root_a_sha256":digest(s),"root_b_original_sha256":digest(old/"rootfs.squashfs"),"root_a_bytes":s.stat().st_size,
        "slot_bytes":PARTS[1][1]*512,"image_bytes":final.stat().st_size,"image_sha256":digest(final),
        "boot_image_sha256":digest(old/"Image"),"boot_dtb_sha256":digest(dtb),"partition_readback_verified":True,
        "compressed_image_verified":True}
    (out/"receipt.json").write_text(json.dumps(result,indent=2)+"\n")
    (out/"SHA256SUMS.txt").write_text(result["image_sha256"]+"  "+final.name+"\n")
    print(json.dumps(result,indent=2),flush=True)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for n in ("work","out","bootconf"):p.add_argument("--"+n,type=Path,required=True)
    a=p.parse_args();compose(a.work,a.out,a.bootconf)