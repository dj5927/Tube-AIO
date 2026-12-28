# Tube-AIO RG DS / RG DS Plus 0.8.0.43.6 (private device trial)
- Installed .43.5 is the exact base.
- Both system slots remain 512 MiB; kernel, DTB and updater are unchanged.
- Runtime and firmware pins must match. This replaces the prior .43.4/.43.5 runtime pair.
- Public home/search metadata only; no API key required. Official embedded player; no playback access bypass. Restricted or unavailable videos cannot be forced to play.
- Compact list: three complete rows and four visible at 640x480, Korean keyboard, standalone A selects / B backs out, game audio modes honor selected gain even before video audio connects.
- Local tests: Python 34; ARM64 metadata actual search 19 rows; PC live home 20; native host/ARM64 audio and browser album/player/metadata fixtures passed. Actual device video playback and sound output remain to be checked.
- Use existing local update procedure. Power off; extract the runtime ZIP to the SD root and overwrite BOTH files under banana/tube-runtime. Copy ONLY your matching model update.tar to banana/updates. Boot then run local update and reboot. No need to re-image. Existing saves remain intact. For previous trial rollback, restore matching previous runtime pair too.
- No public OTA feed or binary distribution.