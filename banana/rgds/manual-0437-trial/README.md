# RG DS / RG DS Plus 0.8.0.43.7 combined private trial

Exact base: .43.6. Both firmware slots stay 512 MiB. The matching sealed SD
runtime and firmware package must be installed together using the same
existing local-update process as .43.6. Do not re-image the card.

- The old default trending kiosk throws a NullPointerException in the
  pinned public metadata extractor. Home uses an ordinary public
  `인기 동영상` search, music uses a music-topic public video search, and
  Shorts uses the actual explicitly typed public search shelf. These
  are public searches, not personalized account recommendations.
- Actual ARM64 test: 20 rows each for home, music and Shorts, with 20
  labeled counts for Shorts after support for its new second-row metadata.
- No link/title strip, no permanent category strip, no separate keyboard
  button. One drop-down menu contains the six categories, with optional
  direct link entry. Search input opens the on-screen keyboard. A compact
  header carries play/pause, stop and the in-game find/close controls.
- 640x480 browser test: four complete rows, five visible, 102px thumbnail,
  full-height audio controls and 274px player section during playback.
- In-game menu suspension retains the existing video worker, iframe,
  sequence, position and queue. A manually paused video stays paused.
  Browser fixture verifies one pause and a resumed same iframe.
- The matching PCM module implements scoped flush/recovery after ALSA
  drop/prepare rather than permanently invalidating the existing game
  stream. ARM64 module and native lifecycle tests passed.
- The single-screen launcher gate is based on known compatible launch
  paths, actual top DRM lease and unowned lower panel; dual-display
  emulators and incompatible or unverified audio/GPU paths are excluded.
- This is an owner device trial, not public OTA. Physical video playback,
  speakers/audio routing, menu timing and each emulator remain to be
  tested on the actual consoles.

To install: power off, extract the matching runtime ZIP to the SD root
and overwrite both sealed files, place only the correct model
`update.tar` in `banana/updates`, boot and use the original local updater.
To return to an earlier trial, restore its matching runtime pair as well.
