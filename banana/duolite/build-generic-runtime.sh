#!/bin/sh
# Run on a scratch ext4 build volume; do not modify a previous build output.
set -eu
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
if [ "$#" != 5 ]; then
 echo "usage: $0 <Buildroot source> <BANANA external> <new output> <download-cache> <ccache>" >&2;exit 2
fi
BR=$1;EX=$2;O=$3;DL=$4;CC=$5
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
mkdir -p "$O" "$CC"
export BR2_DL_DIR="$DL" BR2_CCACHE_DIR="$CC"
if [ ! -e "$O/.config" ]; then make -C "$BR" O="$O" BR2_EXTERNAL="$EX" BR2_DEFCONFIG="$D/runtime-armv8-a.defconfig" defconfig; fi
grep -qx 'BR2_cortex_a53=y' "$O/.config"
grep -qx 'BR2_PACKAGE_WPEWEBKIT_SANDBOX=y' "$O/.config"
grep -qx 'BR2_PACKAGE_WPEWEBKIT_MULTIMEDIA=y' "$O/.config"
grep -qx 'BR2_PACKAGE_WPEWEBKIT=y' "$O/.config"
grep -qx 'BR2_PACKAGE_BUBBLEWRAP=y' "$O/.config"
grep -qx 'BR2_PACKAGE_SDL2=y' "$O/.config"
grep -qx 'BR2_PACKAGE_WPEBACKEND_FDO=y' "$O/.config"
if grep -qx 'BR2_cortex_a55=y' "$O/.config"; then exit 1;fi
# Compile userspace target closure only. The old RG DS firmware is untouched.
make -C "$BR" O="$O" BR2_EXTERNAL="$EX" wpewebkit wpebackend-fdo gst1-libav gst1-plugins-good gst1-plugins-bad ffmpeg sdl2 alsa-lib bubblewrap xdg-dbus-proxy util-linux
if grep -qx 'BR2_PACKAGE_GLIB_NETWORKING=y' "$O/.config"; then make -C "$BR" O="$O" BR2_EXTERNAL="$EX" glib-networking; fi
pkg="$O/host/bin/pkg-config"
cxx="$O/host/bin/aarch64-linux-g++"
test -x "$cxx" || cxx="$O/host/bin/aarch64-buildroot-linux-gnu-g++"
test -x "$cxx"
"$cxx" -std=c++17 -O2 -Wall -Wextra -march=armv8-a $("$pkg" --cflags sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm) "$D/../native/rgds_wpe.cpp" -o "$O/tube-duolite-wpe" $("$pkg" --libs sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm) -pthread
"$cxx" -std=c++17 -O2 -Wall -Wextra -march=armv8-a $("$pkg" --cflags libavformat libavcodec libswresample libavutil) "$D/../native/direct_audio.cpp" -o "$O/tube-duolite-direct-audio" $("$pkg" --libs libavformat libavcodec libswresample libavutil)
echo DUOLITE_ARMV8_A_BUILD_COMPLETE