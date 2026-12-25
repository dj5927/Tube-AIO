#!/usr/bin/env bash
# Link against the exact build's private staged SDK; never build/release firmware.
set -Eeuo pipefail
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath -m "$2"); checkpoint=$(realpath "$3")
if [[ ! -d "$work/metadata/runtime/host" ]]; then
    [[ ! -e "$work" && ! -L "$work" ]]
    (cd "$checkpoint"; sha256sum -c sdk.tar.zst.sha256)
    mkdir -m 700 "$work"
    tar --zstd --no-same-owner -xf "$checkpoint/sdk.tar.zst" -C "$work"
fi
out="$work/metadata/runtime"
python3 "$repo/banana/rgds/verify_wpe_layout.py" --cache "$work/evidence/wpe-CMakeCache.txt" --target "$out/target" > "$work/evidence/wpe-layout.json"
cmp "$repo/banana/rgds/wpe-standalone-layout.mk" "$work/evidence/wpe-layout-source.mk"
grep -qx RGDS_WPE_LAYOUT_VERIFIED "$work/evidence/staged-runtime-ready.txt"
# Prior exact CI log proved GCC 14.3 wrapper name aarch64-linux-g++.
# The toolchain sysroot directory is aarch64-buildroot-linux-gnu, NOT its binary prefix.
cxx="$out/host/bin/aarch64-linux-g++"
[[ -x "$cxx" ]] || { echo "missing exact aarch64-linux-g++ toolchain wrapper" >&2; ls "$out/host/bin" | grep 'aarch64.*g++' || :;exit 1; }
"$cxx" -dumpmachine | grep '^aarch64-'
[[ $(realpath "$("$cxx" -print-sysroot)") == "$(realpath "$out/staging")" ]]
export PATH="$out/host/bin:$PATH" CCACHE_DISABLE=1
export PKG_CONFIG_SYSROOT_DIR="$out/staging"
export PKG_CONFIG_LIBDIR="$out/staging/run/banana/tube-runtime/lib/pkgconfig:$out/staging/usr/lib/pkgconfig:$out/staging/usr/share/pkgconfig"
readelf -h "$out/target/run/banana/tube-runtime/lib/libWPEWebKit-2.0.so.1" | grep AArch64
pkg-config --modversion sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server
"$cxx" -std=c++17 -O2 -Wall -Wextra $(pkg-config --cflags sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server) "$repo/banana/native/rgds_wpe.cpp" -o "$work/tube-rgds-wpe-target" $(pkg-config --libs sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server) -pthread
readelf -h -d --version-info "$work/tube-rgds-wpe-target" > "$work/evidence/rgds-host-abi.txt"
readelf -h "$work/tube-rgds-wpe-target" | grep AArch64
sha256sum "$work/tube-rgds-wpe-target" > "$work/evidence/rgds-host.sha256"
echo 'PASS RGDS relocated WPE target-only app link; no target execution, installation, firmware or distribution proof.'
