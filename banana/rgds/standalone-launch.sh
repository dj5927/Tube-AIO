#!/bin/sh
# RG DS app wrapper candidate. System launcher must already provision the
# verified read-only runtime and drop to a dedicated app user with the exact
# device permissions. Refuse to run as root or with a disabled sandbox.
set -eu
test "$(id -u)" -ne 0 || { echo 'Tube requires a dedicated nonroot user' >&2; exit 1; }
test -z "${WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS+x}" || exit 1
D=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
test -n "${XDG_RUNTIME_DIR:-}" && test -d "$XDG_RUNTIME_DIR" && test -O "$XDG_RUNTIME_DIR"
umask 077
run=$(mktemp -d "$XDG_RUNTIME_DIR/tube-standalone.XXXXXX")
server= player=
cleanup(){
    if [ -n "$player" ]; then kill -TERM "$player" 2>/dev/null || :; wait "$player" 2>/dev/null || :; fi
    if [ -n "$server" ]; then kill -TERM "$server" 2>/dev/null || :; wait "$server" 2>/dev/null || :; fi
    rm -f "$run/ready"
    rmdir "$run" 2>/dev/null || :
}
trap cleanup EXIT
trap 'exit 130' INT TERM HUP
# Use system Python environment before adding the app's private runtime libs.
set -- --port 8765 --mode standalone --game-panels none --ready-file "$run/ready"
if [ -n "${TUBE_LIBRARY_FILE:-}" ]; then set -- "$@" --library-file "$TUBE_LIBRARY_FILE"; else set -- "$@" --sd-library; fi
python3 "$D/../preview.py" "$@" &
server=$!
# API credentials belong only to the local metadata host, not the WPE worker.
unset TUBE_YOUTUBE_DATA_API_KEY
i=0
while [ "$i" -lt 100 ]; do
    kill -0 "$server" 2>/dev/null || exit 1
    [ -f "$run/ready" ] && break
    i=$((i+1)); sleep 0.05
done
test -f "$run/ready"
read -r ready_pid ready_port < "$run/ready"
test "$ready_pid" = "$server" && test "$ready_port" = 8765
# shellcheck source=runtime-env.sh
. "$D/runtime-env.sh"
test -x "$D/../bin/tube-rgds-wpe"
"$D/../bin/tube-rgds-wpe" --rgds-standalone &
player=$!
status=0;wait "$player" || status=$?
player=
exit "$status"
