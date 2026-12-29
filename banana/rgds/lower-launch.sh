#!/bin/sh
# Run only after the native owner passed verified read-only runtime and dropped UID.
# The fixed shell wrapper supplies private SDK libraries, never a DRM/gamepad fd.
set -eu
test "$(id -u)" -ne 0
test "$#" -eq 2 && test "$1" = "--rgds-lower-offscreen"
case "$2" in ''|*[!0-9]*) exit 2;; esac
test "$2" != 0
test -z "${WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS+x}"
test -n "${XDG_RUNTIME_DIR:-}" && test -O "$XDG_RUNTIME_DIR"
# No unscoped ALSA route is allowed for a simultaneous game session.
test "${ALSA_CONFIG_PATH:-}" = "$XDG_RUNTIME_DIR/tube-video.conf"
test -f "$ALSA_CONFIG_PATH" && test ! -L "$ALSA_CONFIG_PATH" && test -O "$ALSA_CONFIG_PATH"
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
. "$D/runtime-env.sh"
# Only the lower panel and its descendants, never the emulator.
if [ "$(cat /etc/banana/board 2>/dev/null)" = rgds-plus ]; then
    (echo 600 > /proc/$$/oom_score_adj) || :
fi
exec "$D/../bin/tube-rgds-wpe" "$@"
