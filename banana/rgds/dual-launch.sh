#!/bin/sh
# Only the trusted native standalone owner supplies four private IPC fds.
set -eu
test "$(id -u)" -ne 0
test "$#" -eq 2 && test "$1" = "--rgds-dual-offscreen"
case "$2" in ''|*[!0-9]*) exit 2;; esac
test "$2" != 0
test -z "${WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS+x}"
test -n "${XDG_RUNTIME_DIR:-}" && test -O "$XDG_RUNTIME_DIR"
test "${ALSA_CONFIG_PATH:-}" = "$XDG_RUNTIME_DIR/tube-video.conf"
test -f "$ALSA_CONFIG_PATH" && test ! -L "$ALSA_CONFIG_PATH" && test -O "$ALSA_CONFIG_PATH"
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
. "$D/runtime-env.sh"
exec "$D/../bin/tube-rgds-wpe" "$@"
