# RGDS Tube direct playback

Build from the Tube-AIO banana-linux tree. The app and lower game panel share the
local UI and playback adapter. Only developer preview uses the iframe. A short
NewPipe process resolves a public ID on selection. WPE hands progressive media
to GStreamer. Combined MP4 up to 360p is preferred, then separate MP4 and M4A
(240p game, 360p standalone). Direct-only mode reports an error when these
formats are unavailable, including manifest-only live streams.

Use a trusted unpacked .43.7-compatible runtime with metadata JRE, extractor
jars, private ALSA module and existing owner integration. From banana/ with
JDK 17 and the RGDS WPE SDK compiler and pkg-config on PATH, run

```sh
mkdir -p build/playback
javac --release 17 -encoding UTF-8 -cp "$BASE/metadata/jars/*" -d build/playback metadata_bridge/PlaybackSource.java
make -C native CXX=aarch64-linux-g++ tube-rgds-wpe
aarch64-linux-strip -o build/tube-rgds-wpe native/tube-rgds-wpe
python3 rgds/stage_playback.py "$BASE" "$NEW_STAGE" build/tube-rgds-wpe build/playback
python3 -m unittest discover -s tests
```

Use a new stage. The helper replaces the three app files from this checkout,
the native worker and the playback jar and source notice. Merge any concurrent
app changes in source before staging. Rebuild squashfs, verify readback, generate
verity metadata and bind the new runtime hash and block count to the matching
firmware before installation. A standalone squashfs cannot replace the installed
verified image directly.

Hardware checks still needed on RGDS and Plus include speaker and headphones,
menu pause/resume, repeated track changes, game-only and mixed audio, frame
times, memory peak and input latency. In game, tap the expand icon and tap the
video to return. Standalone playback occupies the top panel automatically.
