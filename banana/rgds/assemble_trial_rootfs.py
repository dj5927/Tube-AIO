#!/usr/bin/env python3
"""Assemble an isolated RG DS .42 trial rootfs, never a raw device or OTA.

Only regular local files are accepted. Base images remain read-only inputs.
The separate runtime image and verity tree are pinned in the resulting rootfs.
A fresh output directory is mandatory. No mount or device operation is used.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import subprocess
from collections import deque

BASE_HASHES = {
    "rgds": "3af0f712ac1dae8747fb62c76bb3b8087c5098565a47345ceda8575ac141c871",
    "rgds-plus": "9dd256bb7ab1c7a8dae9a79ac7e69ab219e343bc7137b73445d7453f54c8492b",
}
BOOT_HASHES = {
    "usr/bin/banana-ui-session": "6b712feed82111f301e2e895194338d4e80dcba372fc806e3ffb134dfbb6da7a",
    "etc/init.d/rcK": "6ba9f26ec2efaaf72a6b6d0064adab61258c297b7fef458fb9f515b0ec1175fe",
}
HELPERS = ("usr/bin/bwrap", "usr/bin/xdg-dbus-proxy", "usr/bin/setpriv",
           "sbin/losetup", "usr/sbin/dmsetup")
LIB_DIRS = ("lib", "usr/lib")
SLOT_BYTES = 512 * 1024 * 1024
KERNEL_RELEASE = "7.2.7-banana"


def regular(path):
    if not stat.S_ISREG(path.lstat().st_mode):
        raise ValueError(f"not a regular input: {path}")
    return path


def digest(path):
    with regular(path).open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def run(*args, **kw):
    return subprocess.run([str(a) for a in args], check=True, **kw)


def root_path(root, rel):
    """Resolve symlinks with absolute targets interpreted inside the rootfs."""
    p = PurePosixPath(rel)
    if p.is_absolute():
        raise ValueError("expected root-relative path")
    parts = deque(p.parts)
    done = []
    hops = 0
    while parts:
        part = parts.popleft()
        if part in ("", ".", "/"):
            continue
        if part == "..":
            if not done:
                raise ValueError("symlink escapes root")
            done.pop()
            continue
        item = root.joinpath(*done, part)
        if item.is_symlink():
            hops += 1
            if hops > 40:
                raise ValueError("cyclic symlink")
            target = PurePosixPath(os.readlink(item))
            if target.is_absolute():
                done = []
            parts.extendleft(reversed(target.parts))
        else:
            done.append(part)
    return root.joinpath(*done)


def copy_file(src, root, rel, mode):
    """Replace only the named staged entry, not a symlink's referent."""
    regular(src)
    r = PurePosixPath(rel)
    if r.is_absolute() or ".." in r.parts:
        raise ValueError("invalid destination")
    parent = root / str(r.parent)
    if root_path(root, str(r.parent)) != parent:
        raise ValueError("destination parent is redirected")
    parent.mkdir(parents=True, exist_ok=True)
    dst = parent / r.name
    temp = parent / (r.name + ".tube-new")
    with src.open("rb") as inp, temp.open("xb") as out:
        shutil.copyfileobj(inp, out)
    temp.chmod(mode)
    if digest(temp) != digest(src):
        raise ValueError("file copy mismatch")
    os.replace(temp, dst)
    return dst


def needed(path):
    header = run("readelf", "-h", path, capture_output=True, text=True).stdout
    if "AArch64" not in header:
        raise ValueError(f"not ARM64: {path}")
    dynamic = run("readelf", "-d", path, capture_output=True, text=True).stdout
    if re.search(r"\((?:RUNPATH|RPATH)\)", dynamic):
        raise ValueError(f"unexpected runtime search path: {path}")
    return re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", dynamic)


def find_library(root, name):
    if not re.fullmatch(r"[A-Za-z0-9_.+-]+", name):
        raise ValueError("invalid SONAME")
    for directory in LIB_DIRS:
        alias = root / directory / name
        if alias.exists() or alias.is_symlink():
            found = root_path(root, f"{directory}/{name}")
            regular(found)
            return found
    return None


def verify_helpers(target, evidence):
    lines = regular(evidence / "helper-files.sha256").read_text().splitlines()
    recorded = {}
    for line in lines:
        sha, path = line.split(maxsplit=1)
        path = Path(path.strip())
        if not re.fullmatch(r"[0-9a-f]{64}", sha) or not path.is_relative_to(target):
            raise ValueError("invalid helper receipt")
        rel = path.relative_to(target).as_posix()
        if rel in recorded or digest(regular(target / rel)) != sha:
            raise ValueError("helper receipt mismatch")
        recorded[rel] = sha
    if set(recorded) != set(HELPERS):
        raise ValueError("helper receipt incomplete")
    for filename in ("manifest.csv", "host-manifest.csv"):
        if regular(evidence / filename).stat().st_size == 0:
            raise ValueError("missing helper legal evidence")


def install_helpers(root, target):
    todo = []
    copied = {}
    for rel in HELPERS:
        src = regular(target / rel)
        if src.stat().st_mode & 0o6000:
            raise ValueError("privileged helper input")
        dst = copy_file(src, root, rel, 0o755)
        if rel == "sbin/losetup":
            # util-linux 2.41.4's package-specific build lane leaves exactly
            # its .libs RPATH in losetup. Accept only that proven staging path
            # and remove it in the isolated copy, never the original output.
            initial = run("readelf", "-d", dst, capture_output=True, text=True).stdout
            paths = re.findall(r"\((?:RUNPATH|RPATH)\).*?\[([^\]]+)\]", initial)
            if paths:
                expected = str(target.parent / "build/util-linux-2.41.4/.libs")
                if paths != [expected]:
                    raise ValueError("unexpected losetup build search path")
                before = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", initial)
                run("patchelf", "--remove-rpath", dst)
                if needed(dst) != before:
                    raise ValueError("losetup dependencies changed during relocation")
        todo.append(dst)
        copied[rel] = digest(dst)
    seen = set()
    while todo:
        elf = todo.pop()
        if elf in seen:
            continue
        seen.add(elf)
        for name in needed(elf):
            existing = find_library(root, name)
            if existing is not None:
                # Never replace base libraries; loader ABI must pass later.
                continue
            src = find_library(target, name)
            if src is None:
                raise ValueError(f"missing helper dependency {name}")
            rel = "usr/lib/" + name
            dst = copy_file(src, root, rel, 0o755)
            copied[rel] = digest(src)
            todo.append(dst)
    return copied


def verify_runtime(runtime):
    img = regular(runtime / "tube-rgds-runtime-candidate.squashfs")
    tree = regular(runtime / "tube-rgds-runtime-candidate.verity")
    evidence = runtime / "evidence"
    pin = json.loads(regular(evidence / "verity-receipt.json").read_text())
    image_receipt = json.loads(regular(evidence / "runtime-image-receipt.json").read_text())
    for name, f in (("image", img), ("tree", tree)):
        if pin[name] != {"bytes": f.stat().st_size, "sha256": digest(f)}:
            raise ValueError("runtime receipt mismatch")
    if image_receipt["image_sha256"] != pin["image"]["sha256"] or pin.get("tampered_rejected") is not True:
        raise ValueError("runtime image evidence mismatch")
    if (pin["format"], pin["algorithm"], pin["superblock"], pin["data_block_size"],
            pin["hash_block_size"]) != (1, "sha256", False, 4096, 4096):
        raise ValueError("runtime verity format mismatch")
    if pin["data_blocks"] * 4096 != img.stat().st_size:
        raise ValueError("runtime block count mismatch")
    for key in ("root_hash", "salt"):
        if not re.fullmatch(r"[0-9a-f]{64}", pin[key]):
            raise ValueError("runtime digest format mismatch")
    run("veritysetup", "verify", "--no-superblock", "--format=1", "--hash=sha256",
        "--data-block-size=4096", "--hash-block-size=4096",
        f"--data-blocks={pin['data_blocks']}", f"--salt={pin['salt']}",
        img, tree, pin["root_hash"])
    return {**pin, "trial_enabled": True}, image_receipt, img, tree


def loader_gate(root, paths, out):
    loader = root_path(root, "lib/ld-linux-aarch64.so.1")
    regular(loader)
    for rel in paths:
        p = root / rel
        name = p.name
        result = run("qemu-aarch64", "-L", root, loader, "--library-path",
                     f"{root}/lib:{root}/usr/lib", "--list", p, capture_output=True, text=True)
        if "not found" in (result.stdout + result.stderr).lower():
            raise ValueError("loader dependency missing " + rel)
        (out / f"{name}.loader.txt").write_text(result.stdout + result.stderr)


def assemble(args):
    if os.geteuid() != 0:
        raise ValueError("root ownership needed only for the isolated local archive")
    if args.output.exists() or args.output.is_symlink():
        raise ValueError("fresh output directory required")
    args.output.mkdir(mode=0o700)
    out = args.output.resolve(strict=True)
    base = regular(args.base).resolve(strict=True)
    if digest(base) != BASE_HASHES[args.board]:
        raise ValueError("unexpected .42 base hash")
    pin, runtime_receipt, img, tree = verify_runtime(args.runtime)
    commit = run("git", "-C", args.repo, "rev-parse", "HEAD", capture_output=True, text=True).stdout.strip()
    if runtime_receipt["source_commit"] != commit:
        raise ValueError("runtime source mismatch")
    root = out / "rootfs"
    run("unsquashfs", "-no-progress", "-processors", "2", "-d", root, base)
    for rel, expected in BOOT_HASHES.items():
        if digest(root / rel) != expected:
            raise ValueError("unexpected .42 boot script " + rel)
        copy_file(args.boot / rel, root, rel, 0o755)
        run("sh", "-n", root / rel)
    for name in ("runtime_preflight.py", "runtime_owner_check.py", "runtime_mount.py"):
        copy_file(args.repo / "banana/rgds" / name, root, "usr/libexec/banana/tube/" + name, 0o644)
    copy_file(args.repo / "banana/rgds/tube-standalone-app.sh", root,
              "usr/share/banana/apps/Tube-AIO (BananaOS).sh", 0o755)
    ui = copy_file(args.ui, root, "usr/bin/banana-ui", 0o755)
    owner = copy_file(args.runtime / "tube-rgds-standalone-owner-target", root,
                      "usr/libexec/banana/tube/standalone-owner", 0o755)
    for elf in (ui, owner):
        needed(elf)
        run("aarch64-linux-gnu-strip", "--strip-unneeded", elf)
    helper_target = args.helper_target.resolve(strict=True)
    verify_helpers(helper_target, args.helper_evidence.resolve(strict=True))
    copied = install_helpers(root, helper_target)
    modules = root / "lib/modules" / KERNEL_RELEASE
    if not modules.is_dir() or modules.is_symlink() or root_path(root, f"lib/modules/{KERNEL_RELEASE}") != modules:
        raise ValueError("unexpected base module directory")
    stage = args.modules.resolve(strict=True)
    if not (stage / "modules.order").is_file() or digest(stage / "modules.order") != digest(modules / "modules.order"):
        raise ValueError("kernel module list differs")
    old = {p.relative_to(modules) for p in modules.rglob("*.ko")}
    new = {p.relative_to(stage) for p in stage.rglob("*.ko")}
    if old != new or len(new) != 40:
        raise ValueError("kernel module inventory differs")
    for source in sorted(stage.rglob("*")):
        rel = source.relative_to(stage)
        if rel.as_posix() == "build":  # Never include host build link.
            continue
        if source.is_dir() and not source.is_symlink():
            continue
        copy_file(source, root, f"lib/modules/{KERNEL_RELEASE}/{rel.as_posix()}", 0o644)
    # Buildroot's own user tool, using the same trial config. No host user is created.
    users = out / "users.txt"
    users.write_text("banana-tube -1 banana-tube -1 * - - - Tube runtime non-login account\n")
    env = {"PATH": "/usr/sbin:/usr/bin:/sbin:/bin", "BR2_CONFIG": str(args.helper_config), "LC_ALL": "C"}
    run("bash", args.mkusers, users, root, env=env)
    rows = [line.split(":") for line in (root / "etc/passwd").read_text().splitlines()]
    row = next(row for row in rows if row[0] == "banana-tube")
    if row[2] == "0" or row[3] == "0" or sum(r[2] == row[2] for r in rows) != 1 or row[6] not in ("/bin/false", "/sbin/nologin"):
        raise ValueError("invalid trial account")
    shadow = [r.split(":") for r in (root / "etc/shadow").read_text().splitlines()]
    if next(r for r in shadow if r[0] == "banana-tube")[1] not in ("*", "!"):
        raise ValueError("trial account must be locked")
    groups = [r.split(":") for r in (root / "etc/group").read_text().splitlines()]
    if sum(g[2] == row[3] for g in groups) != 1:
        raise ValueError("trial account group must be unique")
    pin_file = out / "pin.json"
    pin_file.write_text(json.dumps(pin, indent=2) + "\n")
    copy_file(pin_file, root, "etc/banana/tube-runtime-pin.json", 0o644)
    gates = out / "abi"; gates.mkdir()
    paths = ("usr/bin/banana-ui", "usr/libexec/banana/tube/standalone-owner", *HELPERS)
    loader_gate(root, paths, gates)
    output = out / "rootfs.squashfs"
    run("mksquashfs", root, output, "-noappend", "-comp", "zstd",
        "-b", "262144", "-processors", "2", "-no-progress")
    if output.stat().st_size > SLOT_BYTES:
        raise ValueError("trial rootfs exceeds the existing 512MiB A/B slot")
    readback = out / "readback"
    run("unsquashfs", "-no-progress", "-processors", "2", "-d", readback, output)
    for rel in (*paths, *copied, *BOOT_HASHES, "etc/banana/tube-runtime-pin.json", "etc/passwd"):
        if digest(root / rel) != digest(readback / rel) or (root / rel).stat().st_mode != (readback / rel).stat().st_mode:
            raise ValueError("rootfs readback mismatch " + rel)
    loader_gate(readback, paths, gates)
    sd = out / "sd-data/banana/tube-runtime"
    sd.mkdir(parents=True)
    for f in (img, tree):
        copy_file(f, sd, f.name, 0o644)
    receipt = {"board": args.board, "source_commit": commit, "base_sha256": digest(base),
               "rootfs_bytes": output.stat().st_size, "free_slot_bytes": SLOT_BYTES-output.stat().st_size,
               "rootfs_sha256": digest(output), "helpers": copied, "runtime": pin,
               "scope": "local regular-file trial rootfs; no OTA, boot image, device install or physical verification",
               "distribution_ready": False}
    (out / "assembly-receipt.json").write_text(json.dumps(receipt, indent=2) + "\n")
    print("TUBE_LOCAL_TRIAL_ROOTFS_OK", json.dumps(receipt))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--board", choices=BASE_HASHES, required=True)
    for name in ("base", "repo", "runtime", "output", "boot", "ui", "helper-target",
                 "helper-config", "helper-evidence", "mkusers", "modules"):
        parser.add_argument("--" + name, type=Path, required=True)
    assemble(parser.parse_args())
