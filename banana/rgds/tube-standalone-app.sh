#!/bin/sh
# Installed in immutable firmware Apps shelf; root native display owner only.
set -eu
test "$(id -u)" -eq 0
test -r /run/banana/tube-runtime-qualified || { echo 'Tube runtime unavailable (not yet verified)' >&2; exit 1; }
top=DSI-2
case "${BANANA_TOP:-}" in DSI-1|DSI-2) top="$BANANA_TOP";; esac
# Root's default HOME is on squashfs. Keep the native SDL/Mesa cache
# separate from the unprivileged browser's session and from SD contents.
# /run is tmpfs; bound Mesa's cache so RG DS Plus is not burdened.
parent=/run/banana
cache="$parent/tube-owner-cache"
umask 077
test -d "$parent" && test ! -L "$parent" && test "$(stat -c '%u:%g' "$parent")" = 0:0 &&
    mode=$(stat -c '%a' "$parent") && test "$((0$mode & 022))" -eq 0 || {
    echo 'Tube owner cache: unsafe runtime parent' >&2; exit 1;
}
if [ ! -e "$cache" ] && [ ! -L "$cache" ]; then
    mkdir -m 700 "$cache" || { echo 'Tube owner cache: mkdir failed' >&2; exit 1; }
fi
test -d "$cache" && test ! -L "$cache" && test "$(stat -c '%u:%g:%a' "$cache")" = 0:0:700 && test -w "$cache" || {
    echo 'Tube owner cache: unsafe or unavailable cache directory' >&2; exit 1;
}
echo 'Tube owner: launching with private writable Mesa cache' >&2
exec /usr/bin/env -i PATH=/usr/bin:/bin:/usr/sbin:/sbin LANG=C.UTF-8 TERM=linux HOME="$cache" XDG_CACHE_HOME="$cache" MESA_SHADER_CACHE_DIR="$cache" MESA_SHADER_CACHE_MAX_SIZE=8M SDL_KMSDRM_FIRST="$top" /usr/libexec/banana/tube/standalone-owner
