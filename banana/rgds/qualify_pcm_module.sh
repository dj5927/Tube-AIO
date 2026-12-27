#!/usr/bin/env bash
# Exact ARM64 PCM module and local null-sink test, no hardware or global ALSA changes.
set -Eeuo pipefail
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath "$2"); out=$(realpath "$3")
staging="$out/host/aarch64-buildroot-linux-gnu/sysroot"; private="$work/private-runtime-stage/runtime"
cxx="$out/host/bin/aarch64-linux-g++"; strip="$out/host/bin/aarch64-linux-strip"
export PATH="$out/host/bin:$PATH" PKG_CONFIG_SYSROOT_DIR="$staging"
export PKG_CONFIG_LIBDIR="$staging/usr/lib/pkgconfig:$staging/usr/share/pkgconfig"
pkg-config --modversion alsa
[[ $(realpath "$("$cxx" -print-sysroot)") == "$(realpath "$staging")" ]]
mkdir -p "$private/lib/alsa-lib"
module="$private/lib/alsa-lib/libasound_module_pcm_tubeprivate.so"; test ! -e "$module"
"$cxx" -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -DPIC -shared $(pkg-config --cflags alsa) "$repo/banana/native/pcm_tubeprivate.cpp" $(pkg-config --libs alsa) -o "$module"
"$strip" --strip-unneeded "$module"
readelf -h -d --version-info "$module" > "$work/evidence/rgds-pcm-module-abi.txt"
readelf -h "$module" | grep AArch64
readelf -Ws "$module" | grep '_snd_pcm_tubeprivate_open'
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror $(pkg-config --cflags alsa) "$repo/banana/tests/alsa_module_test.cpp" $(pkg-config --libs alsa) -o "$work/rgds-alsa-module-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-alsa-module-test" "$module" | tee "$work/evidence/rgds-pcm-null-probe.txt"
grep -q '^TUBE_ALSA_EXTERNAL_MODULE_OK' "$work/evidence/rgds-pcm-null-probe.txt"
sha256sum "$module" > "$work/evidence/rgds-pcm-module.sha256"
echo 'PASS exact RGDS PCM module + offline ARM64 scoped ALSA null fixture; physical mixer not tested.'
