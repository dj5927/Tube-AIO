#!/usr/bin/env bash
# Source/build qualification only. Never makes a kernel/rootfs or a released runtime binary.
set -Eeuo pipefail
umask 077
[[ $# == 5 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath -m "$2"); cc=$(realpath -m "$3"); checkpoint=$(realpath -m "$4"); downloads=$(realpath -m "$5")
[[ "$cc" != "$work"/* && "$checkpoint" != "$work"/* && "$downloads" != "$work"/* ]]
mkdir -p "$cc" "$checkpoint" "$downloads"
[[ ! -e "$work" && ! -L "$work" ]]
# WPE is large; abort honestly rather than fill a runner's disk.
(( $(df -Pk "$(dirname "$work")" | awk 'NR==2{print $4}') >= 24*1024*1024 )) || { echo 'RGDS runtime build requires at least 24 GiB free'; exit 78; }
mkdir -m 700 "$work"; cd "$work"
mkdir -m 700 home tmp cache evidence
export HOME="$work/home" TMPDIR="$work/tmp" LC_ALL=C.UTF-8 TZ=UTC
export GIT_CONFIG_NOSYSTEM=1 GIT_CONFIG_GLOBAL=/dev/null GIT_TERMINAL_PROMPT=0
export XDG_CACHE_HOME="$work/cache" CCACHE_DIR="$cc"
rgds=68c50cf057f88a7c596839e26c0acea32e3a907c
br=679b9ead7620bbf193620d1ebf56f53c1764d37a
git clone --depth 1 --filter=blob:none --sparse https://github.com/dj5927/BananaLinux.git rgds-source
if [[ $(git -C rgds-source rev-parse HEAD) != "$rgds" ]]; then git -C rgds-source fetch --depth 1 origin "$rgds"; git -C rgds-source checkout --detach "$rgds"; fi
git -C rgds-source sparse-checkout set buildroot
[[ $(git -C rgds-source rev-parse HEAD) == "$rgds" ]]
git clone --depth 1 --branch 2026.02.3 https://github.com/buildroot/buildroot.git buildroot
[[ $(git -C buildroot rev-parse HEAD) == "$br" ]]
python3 "$repo/banana/rgds/prepare_runtime.py" --rgds "$work/rgds-source" --buildroot "$work/buildroot" --out "$work/metadata"
python3 "$repo/banana/rgds/archive_plan.py" --metadata "$work/metadata" --buildroot "$work/buildroot" --external "$work/rgds-source/buildroot" > "$work/evidence/source-plan.json"
python3 - "$repo/banana/rgds/metadata-receipt.json" "$work/metadata/receipt.json" "$work/evidence/source-plan.json" <<'PY'
import json,hashlib,sys
old,new,plan=map(lambda p:json.load(open(p)),sys.argv[1:]);
for k in ('source','buildroot','baseline_count','runtime_count','runtime_added','runtime_removed','runtime_dependency_closure','dependency_graph_sha256','versions'):
 if old[k]!=new[k]:raise SystemExit('metadata changed: '+k)
digest=hashlib.sha256(json.dumps(plan['archives'],sort_keys=True,separators=(',',':')).encode()).hexdigest()
if plan['count']!=93 or digest!='88a14b72524e70da521e34672a20ea153632870f0a78cd443b1a17209ec545d7':raise SystemExit('source archive plan changed')
print('RGDS_RUNTIME_EXACT_PLAN',plan['count'],digest)
PY
cp "$work/metadata/receipt.json" "$work/evidence/metadata.json"
out="$work/metadata/runtime"; dl="$downloads"
# Apply the reviewed private WPE prefix only after metadata/source closure is
# checked. This changes placement, not version, dependencies or sandbox policy.
cat "$repo/banana/rgds/wpe-standalone-layout.mk" >> "$work/buildroot/package/wpewebkit/wpewebkit.mk"
cp "$repo/banana/rgds/wpe-standalone-layout.mk" "$work/evidence/wpe-layout-source.mk"
sha256sum "$work/evidence/wpe-layout-source.mk" > "$work/evidence/wpe-layout-source.sha256"
args=(-C "$work/buildroot" O="$out" BR2_EXTERNAL="$work/rgds-source/buildroot" BR2_DL_DIR="$dl" BR2_CMAKE_CANDIDATES= BR2_PRIMARY_SITE= BR2_BACKUP_SITE= BR2_CCACHE_DIR="$cc")
roots=(wpewebkit sdl2 bubblewrap xdg-dbus-proxy gst1-plugins-base gst1-plugins-good gst1-plugins-bad gst1-libav)
source_targets=();legal_targets=()
for r in "${roots[@]}"; do source_targets+=("$r-all-source"); legal_targets+=("$r-all-legal-info"); done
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
# 51762901367: official cmake.org timed out three times; Kitware's official
# GitHub v4.2.3 source asset has the exact same Buildroot SHA256.
seed_archive cmake/cmake-4.2.3.tar.gz \
  7efaccde8c5a6b2968bad6ce0fe60e19b6e10701a12fce948c2bf79bac8a11e9 \
  https://github.com/Kitware/CMake/releases/download/v4.2.3/cmake-4.2.3.tar.gz
make "${args[@]}" -j2 "${source_targets[@]}"
python3 "$repo/banana/rgds/archive_plan.py" --metadata "$work/metadata" --buildroot "$work/buildroot" --external "$work/rgds-source/buildroot" --dl "$dl" > "$work/evidence/source-verified.json"
uid=$(id -u);gid=$(id -g);original_ns=$(readlink /proc/self/ns/net)
# Fresh exact cold downloads only; no package code can use network during legal/compile.
offline(){ sudo -n unshare --net -- setpriv --reuid="$uid" --regid="$gid" --clear-groups --no-new-privs env -i PATH=/usr/bin:/bin HOME="$HOME" TMPDIR="$TMPDIR" LC_ALL=C.UTF-8 TZ=UTC XDG_CACHE_HOME="$XDG_CACHE_HOME" CCACHE_DIR="$CCACHE_DIR" bash -ec '[[ $(readlink /proc/self/ns/net) != "$1" ]]; shift; ulimit -S -s 65536; exec "$@"' _ "$original_ns" "$@"; }
offline make "${args[@]}" -j1 legal-info-prepare "${legal_targets[@]}" 2>&1 | tee "$work/evidence/legal.log"
test -s "$out/legal-info/manifest.csv"; test -s "$out/legal-info/host-manifest.csv"
cp "$out/legal-info/manifest.csv" "$out/legal-info/host-manifest.csv" "$work/evidence/"
if [[ -f "$out/legal-info/.warnings" ]]; then cp "$out/legal-info/.warnings" "$work/evidence/legal-warnings.txt"; fi
# Hash actual notices, do not publish source archives or target binaries.
(cd "$out/legal-info"; find licenses host-licenses -type f -print0 | sort -z | xargs -0 -r sha256sum) > "$work/evidence/legal-notices.sha256"
offline make "${args[@]}" -j1 "${roots[@]}" 2>&1 | tee "$work/build.log"
# Save bounded, text-only evidence before later layout checks.
grep -E '>>> wpewebkit 2\.50\.5 (Configuring|Building|Installing)' "$work/build.log" > "$work/evidence/wpe-build-stages.txt" || :
"$out/host/bin/ccache" -s > "$work/evidence/ccache-statistics.txt" || :
# No target-finalize: it would build unrelated firmware.
# Checkpoint the exact SDK/source notices before attempting any app link, so
# a final compiler/ABI gate can be fixed without recompiling WPE.
# Ask the pinned Buildroot CMake infrastructure for its actual package
# directory. WPE 2.50.5 uses the default in-source build (no buildroot-build).
# Retain concrete compile/install stamps and cache origin; never pick an
# unrelated CMakeCache.txt by searching the build tree.
offline make "${args[@]}" -s --no-print-directory printvars \
    VARS='WPEWEBKIT_VERSION WPEWEBKIT_DIR WPEWEBKIT_BUILDDIR WPEWEBKIT_SUPPORTS_IN_SOURCE_BUILD' \
    > "$work/evidence/wpe-build-variables.txt"
python3 - "$out" "$work/evidence/wpe-build-variables.txt" "$work/evidence/wpe-CMakeCache.txt" <<'PY'
import pathlib, re, shutil, sys
out, metadata, evidence = map(pathlib.Path, sys.argv[1:])
keys = {'WPEWEBKIT_VERSION','WPEWEBKIT_DIR','WPEWEBKIT_BUILDDIR','WPEWEBKIT_SUPPORTS_IN_SOURCE_BUILD'}
values = {}
for line in metadata.read_text().splitlines():
    key, sep, value = line.partition('=')
    if sep and key in keys:
        if key in values:
            raise SystemExit('duplicate WPE build metadata: '+key)
        values[key] = value
if values.keys() != keys or values['WPEWEBKIT_VERSION'] != '2.50.5':
    raise SystemExit('missing or unexpected WPE build metadata')
source = out.resolve(strict=True)/'build'/'wpewebkit-2.50.5'
support = values['WPEWEBKIT_SUPPORTS_IN_SOURCE_BUILD']
if support not in ('YES','NO'):
    raise SystemExit('unexpected WPE CMake directory policy')
build = source if support == 'YES' else source/'buildroot-build'
for key, expected in [('WPEWEBKIT_DIR',source),('WPEWEBKIT_BUILDDIR',build)]:
    actual = pathlib.Path(values[key])
    if not actual.is_absolute() or actual.resolve(strict=True) != expected or not actual.is_dir() or actual.is_symlink():
        raise SystemExit('unexpected '+key)
for name in ('.stamp_built','.stamp_staging_installed','.stamp_target_installed'):
    stamp = source/name
    if not stamp.is_file() or stamp.is_symlink():
        raise SystemExit('missing WPE compile/install stamp: '+name)
cache = build/'CMakeCache.txt'
if cache.is_symlink() or not cache.is_file() or not cache.stat().st_size:
    raise SystemExit('actual WPE CMake cache missing: '+str(cache))
origin = {}
for line in cache.read_text().splitlines():
    match = re.fullmatch(r'(CMAKE_HOME_DIRECTORY|CMAKE_CACHEFILE_DIR):INTERNAL=(.*)',line)
    if match:
        if match[1] in origin:
            raise SystemExit('duplicate CMake cache origin')
        origin[match[1]] = pathlib.Path(match[2]).resolve(strict=True)
if origin != {'CMAKE_HOME_DIRECTORY':source,'CMAKE_CACHEFILE_DIR':build}:
    raise SystemExit('WPE CMake cache origin mismatch')
shutil.copyfile(cache,evidence)
print('RGDS_WPE_CACHE_AND_INSTALL_STAMPS',support,cache)
PY
python3 "$repo/banana/rgds/verify_wpe_layout.py" --cache "$work/evidence/wpe-CMakeCache.txt" --target "$out/target" > "$work/evidence/wpe-layout.json"
(cd "$out/target"; find usr/lib usr/libexec run/banana/tube-runtime -type f -print0 | sort -z | xargs -0 -r sha256sum) > "$work/evidence/target-library-file-sha256.txt"
# Target-only package installs leave BASE_DIR/staging absent. The pinned
# Buildroot STAGING_DIR is HOST_DIR/GNU_TARGET_NAME/sysroot; validate both
# actual make variables and compiler-reported sysroot before checkpointing.
offline make "${args[@]}" -s --no-print-directory printvars \
    VARS='HOST_DIR STAGING_DIR STAGING_SUBDIR GNU_TARGET_NAME TARGET_DIR' \
    > "$work/evidence/sdk-build-variables.txt"
python3 "$repo/banana/rgds/sdk_checkpoint.py" record --out "$out" \
    --variables "$work/evidence/sdk-build-variables.txt" --receipt "$work/evidence/sdk-layout.json"
printf 'RGDS_WPE_LAYOUT_VERIFIED\n' > "$work/evidence/staged-runtime-ready.txt"
# The real sysroot is already contained in host; never archive the absent
# staging-finalize compatibility link, or any unrelated Buildroot output.
tar --zstd -cf "$checkpoint/sdk.tar.zst.partial" -C "$work" metadata/runtime/host metadata/runtime/target metadata/runtime/legal-info evidence
python3 "$repo/banana/rgds/sdk_checkpoint.py" archive "$checkpoint/sdk.tar.zst.partial"
mv "$checkpoint/sdk.tar.zst.partial" "$checkpoint/sdk.tar.zst"
(cd "$checkpoint";sha256sum sdk.tar.zst > sdk.tar.zst.sha256)
echo 'PASS RGDS relocated WPE target-only build and checkpoint; app ABI validation still pending.'
