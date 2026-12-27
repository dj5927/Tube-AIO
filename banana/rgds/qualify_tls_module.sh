#!/usr/bin/env bash
# Exact pinned glib-networking supplement, built against the immutable restored
# target SDK without rebuilding WPE or weakening TLS. No binary distribution.
set -Eeuo pipefail
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath "$2"); out=$(realpath "$3")
staging="$out/host/aarch64-buildroot-linux-gnu/sysroot"
private="$work/private-runtime-stage/runtime"
[[ -d "$private/lib/gio/modules" || -d "$private/lib" ]]
source="$work/tls-source"; mkdir -m 700 "$source"
archive="$source/glib-networking-2.76.0.tar.xz"
# Local builds prefetch the exact archive, then compile in an offline namespace.
if [[ -n ${TUBE_TLS_ARCHIVE:-} ]]; then
    [[ -f "$TUBE_TLS_ARCHIVE" && ! -L "$TUBE_TLS_ARCHIVE" ]]
    cp -- "$TUBE_TLS_ARCHIVE" "$archive"
else
    curl --fail --location --retry 2 --connect-timeout 15 --max-time 120 \
        https://download.gnome.org/sources/glib-networking/2.76/glib-networking-2.76.0.tar.xz -o "$archive"
fi
printf '%s  %s\n' 149a05a179e629a538be25662aa324b499d7c4549c5151db5373e780a1bf1b9a "$archive" | sha256sum -c -
tar -xf "$archive" --no-same-owner -C "$source"
tree="$source/glib-networking-2.76.0"
printf '%s  %s\n' dc626520dcd53a22f727af3ee42c770e56c97a64fe3adb063799d8ab032fe551 "$tree/COPYING" | sha256sum -c -
c="$out/host/bin/aarch64-linux-gcc"; ar="$out/host/bin/aarch64-linux-ar"; strip="$out/host/bin/aarch64-linux-strip"; pc="$out/host/bin/pkg-config"
for f in "$c" "$ar" "$strip" "$pc" "$out/host/bin/meson"; do test -x "$f"; done
[[ $(realpath "$("$c" -print-sysroot)") == "$(realpath "$staging")" ]]
cat > "$source/cross.ini" <<EOF
[binaries]
c = '$c'
ar = '$ar'
strip = '$strip'
pkg-config = '$pc'
[host_machine]
system = 'linux'
cpu_family = 'aarch64'
cpu = 'aarch64'
endian = 'little'
[properties]
needs_exe_wrapper = true
sys_root = '$staging'
pkg_config_libdir = ['$staging/usr/lib/pkgconfig','$staging/usr/share/pkgconfig']
EOF
export PATH="$out/host/bin:$PATH" PKG_CONFIG_SYSROOT_DIR="$staging"
export PKG_CONFIG_LIBDIR="$staging/usr/lib/pkgconfig:$staging/usr/share/pkgconfig"
"$out/host/bin/meson" setup "$source/build" "$tree" --cross-file "$source/cross.ini"    --prefix=/usr --libdir=lib --buildtype=release --wrap-mode=nodownload    -Ddefault_library=shared -Dgnutls=disabled -Dopenssl=enabled -Dlibproxy=disabled -Dgnome_proxy=disabled
"$out/host/bin/meson" compile -C "$source/build" -j2 gioopenssl
module="$source/build/tls/openssl/libgioopenssl.so"
test -s "$module"
readelf -h "$module" | grep AArch64
mkdir -p "$private/lib/gio/modules"
dest="$private/lib/gio/modules/libgioopenssl.so"
test ! -e "$dest"; cp "$module" "$dest"
# Remove only the verified SDK/build directory RPATH, if emitted.
readelf -d "$dest" > "$work/evidence/tls-module-before.txt"
python3 - "$dest" "$work" <<'PY'
import pathlib,re,subprocess,sys
p=pathlib.Path(sys.argv[1]); root=sys.argv[2]+"/"
s=subprocess.check_output(["readelf","-d",str(p)],text=True)
rpaths=re.findall(r"\((?:RPATH|RUNPATH)\).*?\[(.*?)\]",s)
if rpaths:
    entries=[x for v in rpaths for x in v.split(":")]
    if not all(x.startswith(root) for x in entries):
        raise SystemExit("TLS module unexpected RPATH")
    subprocess.check_call(["patchelf","--remove-rpath",str(p)])
PY
"$strip" --strip-unneeded "$dest"
readelf -h -d --version-info "$dest" > "$work/evidence/tls-module-abi.txt"
python3 - "$work/evidence/tls-module-before.txt" "$work/evidence/tls-module-abi.txt" "$private" <<'PY'
import re,sys,pathlib
before,after,root=map(pathlib.Path,sys.argv[1:])
needed=lambda text: re.findall(r"\(NEEDED\).*?\[(.*?)\]",text)
a,b=needed(before.read_text()),needed(after.read_text())
if a!=b:raise SystemExit("TLS module dependency ABI changed")
system={"libc.so.6","libm.so.6","libgcc_s.so.1","libstdc++.so.6","libdl.so.2","libpthread.so.0","libatomic.so.1"}
for name in b:
    if name not in system and not (root/"lib"/name).is_file():raise SystemExit("Unresolved TLS dependency "+name)
PY
cp "$tree/COPYING" "$work/evidence/glib-networking-COPYING"
sha256sum "$dest" > "$work/evidence/tls-module.sha256"
# ABI-only/offline execution: verify GLib sees a real TLS backend, not the dummy.
cat > "$source/probe.c" <<'C'
#include <gio/gio.h>
#include <stdio.h>
int main(void) {
    GTlsBackend *backend = g_tls_backend_get_default();
    if (!g_tls_backend_supports_tls(backend)) return 1;
    printf("TUBE_GIO_TLS_BACKEND_OK %s\n", G_OBJECT_TYPE_NAME(backend));
    return 0;
}
C
"$c" $(pkg-config --cflags gio-2.0) "$source/probe.c" -o "$source/probe" $(pkg-config --libs gio-2.0)
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" -E "GIO_MODULE_DIR=$private/lib/gio/modules" "$source/probe" | tee "$work/evidence/tls-backend-probe.txt"
grep -q '^TUBE_GIO_TLS_BACKEND_OK ' "$work/evidence/tls-backend-probe.txt"
echo 'PASS verified OpenSSL GIO TLS module and offline AArch64 backend probe; device CA and live HTTPS unverified.'
