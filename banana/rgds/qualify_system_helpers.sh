#!/bin/bash
set -Eeuo pipefail
umask 077
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1");work=$(realpath -m "$2");dl=$(realpath -m "$3")
[[ ! -e "$work" && ! -L "$work" ]]
mkdir -m 700 "$work";mkdir -p "$dl";cd "$work"
mkdir evidence
export LC_ALL=C.UTF-8 TZ=UTC GIT_TERMINAL_PROMPT=0
rgds=58bb93ac485114e29ae2a55a88e1dd088d88d2a5
br=679b9ead7620bbf193620d1ebf56f53c1764d37a
git clone --depth 1 --filter=blob:none --sparse https://github.com/dj5927/BananaLinux.git rgds-source
git -C rgds-source fetch --depth 1 origin "$rgds"
git -C rgds-source checkout --detach "$rgds"
git -C rgds-source sparse-checkout set buildroot
[[ $(git -C rgds-source rev-parse HEAD) == "$rgds" ]]
git -C rgds-source apply --check --whitespace=error-all "$repo/banana/rgds/rgds042-tube-runtime-integrity-review.patch"
git -C rgds-source apply --whitespace=error-all "$repo/banana/rgds/rgds042-tube-runtime-integrity-review.patch"
git clone --depth 1 --branch 2026.02.3 https://github.com/buildroot/buildroot.git buildroot
[[ $(git -C buildroot rev-parse HEAD) == "$br" ]]
out="$work/out";mkdir "$out"
cat rgds-source/buildroot/configs/banana_rgds_defconfig > trial.defconfig
printf '\nBR2_DOWNLOAD_FORCE_CHECK_HASHES=y\nBR2_JLEVEL=2\n' >> trial.defconfig
args=(-C "$work/buildroot" O="$out" BR2_EXTERNAL="$work/rgds-source/buildroot" BR2_DL_DIR="$dl" BR2_CMAKE_CANDIDATES= BR2_PRIMARY_SITE= BR2_BACKUP_SITE=)
make "${args[@]}" BR2_DEFCONFIG="$work/trial.defconfig" defconfig
for k in BR2_PACKAGE_BUBBLEWRAP BR2_PACKAGE_XDG_DBUS_PROXY BR2_PACKAGE_UTIL_LINUX_SETPRIV BR2_PACKAGE_UTIL_LINUX_LOSETUP BR2_PACKAGE_LVM2; do grep -qx "$k=y" "$out/.config"; done
grep -qx '# BR2_PACKAGE_LVM2_STANDARD_INSTALL is not set' "$out/.config"
cp "$out/.config" evidence/helper-build-config.txt
make -s "${args[@]}" show-info > evidence/helper-dependency-metadata.json
# The pinned zlib 1.3.2 xz was retired from zlib.net (observed HTTP 404).
# The maintainer's v1.3.2 release publishes the identical SHA256; never change
# dependency versions or disable Buildroot's force-hash verification.
# Approved upstream release asset mirrors for the identical pinned archives.
# A cache hit is still checked against the Buildroot source hash before use.
seed_archive(){
    local file="$1" hash="$2" url="$3" dest="$dl/$1"
    mkdir -p "$(dirname "$dest")"
    if [[ -f "$dest" ]] && printf '%s  %s\n' "$hash" "$dest" | sha256sum -c -; then return; fi
    curl --fail --location --retry 2 --connect-timeout 15 --max-time 180 "$url" -o "$dest.part"
    printf '%s  %s\n' "$hash" "$dest.part" | sha256sum -c -
    mv "$dest.part" "$dest"
}
seed_archive libzlib/zlib-1.3.2.tar.xz \
  d7a0654783a4da529d1bb793b7ad9c3318020af77667bcae35f95d0e42a792f3 \
  https://github.com/madler/zlib/releases/download/v1.3.2/zlib-1.3.2.tar.xz
roots=(bubblewrap xdg-dbus-proxy util-linux lvm2)
for package in "${roots[@]}"; do
    make "${args[@]}" "$package-all-source"
    make "${args[@]}" "$package-all-legal-info"
done
make "${args[@]}" "${roots[@]}"
sysroot="$out/host/aarch64-buildroot-linux-gnu/sysroot"
target="$out/target"
for binary in bwrap xdg-dbus-proxy setpriv losetup dmsetup; do
    file=
    for directory in usr/bin usr/sbin bin sbin; do
        if [[ -f "$target/$directory/$binary" && ! -L "$target/$directory/$binary" ]]; then
            file="$target/$directory/$binary"; break
        fi
    done
    [[ -n "$file" && -x "$file" ]]
    readelf -h -d --version-info "$file" > "evidence/$binary.elf.txt"
    readelf -h "$file" | grep AArch64
    stat -c '%a %s %n' "$file" >> evidence/helper-files.txt
    sha256sum "$file" >> evidence/helper-files.sha256
    if [[ "$binary" == dmsetup ]]; then
        qemu-aarch64 -L "$sysroot" "$file" help > "evidence/$binary.probe.txt" 2>&1 || grep -qi 'usage' "evidence/$binary.probe.txt"
    elif [[ "$binary" == bwrap ]]; then
        [[ ! -u "$file" ]]
        qemu-aarch64 -L "$sysroot" "$file" --version > "evidence/$binary.probe.txt" 2>&1
    else
        qemu-aarch64 -L "$sysroot" "$file" --version > "evidence/$binary.probe.txt" 2>&1
    fi
done
for f in manifest.csv host-manifest.csv; do
    [[ -f "$out/legal-info/$f" ]] && cp "$out/legal-info/$f" "evidence/$f"
done
echo 'TUBE_SYSTEM_HELPERS_TARGET_OK separate utility build and informational probes; no device or rootfs'
