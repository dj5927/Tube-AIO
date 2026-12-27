#!/bin/sh
# Installed in immutable firmware Apps shelf; root native display owner only.
set -eu
test "$(id -u)" -eq 0
test -r /run/banana/tube-runtime-qualified || { echo 'Tube runtime unavailable (not yet verified)' >&2; exit 1; }
top=DSI-2
case "${BANANA_TOP:-}" in DSI-1|DSI-2) top="$BANANA_TOP";; esac
exec /usr/bin/env -i PATH=/usr/bin:/bin:/usr/sbin:/sbin LANG=C.UTF-8 TERM=linux SDL_KMSDRM_FIRST="$top" /usr/libexec/banana/tube/standalone-owner
