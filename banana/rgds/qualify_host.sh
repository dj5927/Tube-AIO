#!/usr/bin/env bash
# Link against the exact build's private staged SDK; never build/release firmware.
set -Eeuo pipefail
export LC_ALL=C.UTF-8 TZ=UTC
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath -m "$2"); checkpoint=$(realpath "$3")
if [[ ! -d "$work/metadata/runtime/host" ]]; then
    [[ ! -e "$work" && ! -L "$work" ]]
    (cd "$checkpoint"; sha256sum -c sdk.tar.zst.sha256)
    python3 "$repo/banana/rgds/sdk_checkpoint.py" archive "$checkpoint/sdk.tar.zst"
    mkdir -m 700 "$work"
    tar --zstd --no-same-owner -xf "$checkpoint/sdk.tar.zst" -C "$work"
fi
out="$work/metadata/runtime"
python3 "$repo/banana/rgds/sdk_checkpoint.py" verify --out "$out" --receipt "$work/evidence/sdk-layout.json"
staging="$out/host/aarch64-buildroot-linux-gnu/sysroot"
python3 "$repo/banana/rgds/verify_wpe_layout.py" --cache "$work/evidence/wpe-CMakeCache.txt" --target "$out/target" > "$work/evidence/wpe-layout.json"
cmp "$repo/banana/rgds/wpe-standalone-layout.mk" "$work/evidence/wpe-layout-source.mk"
grep -qx RGDS_WPE_LAYOUT_VERIFIED "$work/evidence/staged-runtime-ready.txt"
# Same pinned metadata and every source archive verification receipt must
# survive the checkpoint; never accept a merely present SDK directory.
python3 - "$repo/banana/rgds/metadata-receipt.json" "$work/evidence/metadata.json" \
    "$repo/banana/rgds/archive-plan.json" "$work/evidence/source-verified.json" <<'PY'
import json,sys
old,new,plan,verified=map(lambda p:json.load(open(p)),sys.argv[1:])
for k in ('source','buildroot','baseline_count','runtime_count','runtime_added','runtime_removed','runtime_dependency_closure','dependency_graph_sha256','versions'):
    if old[k]!=new[k]:raise SystemExit('checkpoint metadata changed: '+k)
entries=verified.get('archives',[])
if verified.get('bytes_verified') is not True or verified.get('count')!=93 or len(entries)!=93:
    raise SystemExit('checkpoint lacks verified source archives')
actual={}
for row in entries:
    key=row['path']
    if key in actual or type(row['bytes']) is not int or row['bytes']<=0:
        raise SystemExit('invalid source archive receipt')
    actual[key]=row['pinned_hashes']
if actual!=plan['archives']:raise SystemExit('checkpoint archive hashes changed')
PY
# Prior exact CI log proved GCC 14.3 wrapper name aarch64-linux-g++.
# The toolchain sysroot directory is aarch64-buildroot-linux-gnu, NOT its binary prefix.
cxx="$out/host/bin/aarch64-linux-g++"
[[ -x "$cxx" ]] || { echo "missing exact aarch64-linux-g++ toolchain wrapper" >&2; ls "$out/host/bin" | grep 'aarch64.*g++' || :;exit 1; }
"$cxx" -dumpmachine | grep '^aarch64-'
[[ $(realpath "$("$cxx" -print-sysroot)") == "$(realpath "$staging")" ]]
# Recheck all actual staged target library content and legal notices from the
# exact build, on cache restore as well as the same-run app link.
(cd "$out/target"; find usr/lib usr/libexec run/banana/tube-runtime -type f -print0 | sort -z | xargs -0 -r sha256sum) | cmp - "$work/evidence/target-library-file-sha256.txt"
(cd "$out/legal-info"; find licenses host-licenses -type f -print0 | sort -z | xargs -0 -r sha256sum) | cmp - "$work/evidence/legal-notices.sha256"
cmp "$out/legal-info/manifest.csv" "$work/evidence/manifest.csv"
cmp "$out/legal-info/host-manifest.csv" "$work/evidence/host-manifest.csv"
export PATH="$out/host/bin:$PATH" CCACHE_DISABLE=1
export PKG_CONFIG_SYSROOT_DIR="$staging"
export PKG_CONFIG_LIBDIR="$staging/run/banana/tube-runtime/lib/pkgconfig:$staging/usr/lib/pkgconfig:$staging/usr/share/pkgconfig"
readelf -h "$out/target/run/banana/tube-runtime/lib/libWPEWebKit-2.0.so.1" | grep AArch64
pkg-config --modversion sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm
"$cxx" -std=c++17 -O2 -Wall -Wextra $(pkg-config --cflags sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm) "$repo/banana/native/rgds_wpe.cpp" -o "$work/tube-rgds-wpe-target" $(pkg-config --libs sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm) -pthread
readelf -h -d --version-info "$work/tube-rgds-wpe-target" > "$work/evidence/rgds-host-abi.txt"
readelf -h "$work/tube-rgds-wpe-target" | grep AArch64
sha256sum "$work/tube-rgds-wpe-target" > "$work/evidence/rgds-host.sha256"
echo 'PASS RGDS relocated WPE target-only app link; no target execution, installation, firmware or distribution proof.'
python3 "$repo/banana/rgds/qualify_runtime_closure.py" --target "$out/target" --host "$work/tube-rgds-wpe-target" --for-private-stage > "$work/evidence/runtime-elf-closure.json"
test -x "$out/host/bin/aarch64-linux-strip"
python3 "$repo/banana/rgds/stage_runtime.py" --target "$out/target" --host "$work/tube-rgds-wpe-target" --report "$work/evidence/runtime-elf-closure.json" --out "$work/private-runtime-stage" --strip "$out/host/bin/aarch64-linux-strip" --patchelf "$(command -v patchelf)" > "$work/evidence/private-runtime-stage.json"
echo 'PASS private target-stage dependency/RPATH/ABI checks; firmware sandbox, legal and device execution still required.'
# Standalone root owner only links system SDL/ALSA; no browser library.
"$cxx" -std=c++17 -O2 -Wall -Wextra -Werror -pthread $(pkg-config --cflags sdl2 alsa) "$repo/banana/native/standalone_owner.cpp" $(pkg-config --libs sdl2 alsa) -o "$work/tube-rgds-standalone-owner-target"
readelf -h -d --version-info "$work/tube-rgds-standalone-owner-target" > "$work/evidence/standalone-owner-abi.txt"
readelf -h "$work/tube-rgds-standalone-owner-target" | grep AArch64
if readelf -d "$work/tube-rgds-standalone-owner-target" | grep -Ei 'NEEDED.*(webkit|wpe|gstreamer)|RPATH|RUNPATH'; then exit 1; fi
echo 'TUBE_STANDALONE_OWNER_ABI_OK root native display/audio only; not device execution'
