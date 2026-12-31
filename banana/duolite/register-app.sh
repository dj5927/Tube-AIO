#!/bin/sh
# Only register the immutable standalone app. Existing Store tiles stay intact.
set -eu
[ "$(cat /etc/banana/board)" = duolite ] || exit 0
[ ! -e /run/banana/data-failed ] || exit 0
for d in /data /data/store /data/store/tiles; do
    test ! -L "$d" || exit 1
    if [ ! -e "$d" ]; then mkdir "$d"; fi
    test -d "$d" || exit 1
done
tile='/data/store/tiles/Tube-AIO (BananaOS).sh'
if [ ! -e "$tile" ] && [ ! -L "$tile" ]; then
    (set -C; umask 022; printf '%s\n' '#!/bin/sh' 'if [ ! -f /usr/libexec/banana/tube-duolite/launch.py ]; then echo "Tube AIO is unavailable in this firmware slot." >&2; exit 0; fi' 'exec /usr/bin/python3 -B -E -s /usr/libexec/banana/tube-duolite/launch.py' > "$tile")
    chmod 755 "$tile"
fi
