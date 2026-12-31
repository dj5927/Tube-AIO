# Duo Lite standalone Tube AIO

The app is based on the **actual RG DS 0.8.0.54 runtime used unchanged by
0.8.0.55**, with source commit 424ae7b. This branch is restricted to
standalone Apps launches: no game or in-game bottom-panel hooks.

Target: current Duo Lite Beta86, exact OTA SHA-256
f83f029f19d755a52efabb16e4ab3f7fb782cd51581c6bdce22c4fc386d85e0b.
The kernel Image is unchanged from the verified Beta74 image and includes
user/PID/net namespaces, seccomp, and squashfs support.

## Done
- Native target owner builds with ARMv8-A and uses the actual Duo SDL2/ALSA
  SDK. The offscreen WPE IPC canvas remains 640x480 per panel.
- Detect upper 1080x1920 physical/1920x1080 logical and lower 1280x960.
  Native rotated scanout, upper virtual widescreen CSS, normalized touch
  inverse and lower 4:3 layout preserve the RGDS UI and controls.
- Pure geometry tests and Cortex-A53 QEMU target SDL pixel test PASS.
  Both actual offscreen output dimensions and center/off-center pointer
  transforms are tested, not physical DRM.
- Add only the dedicated unprivileged worker, verified immutable runtime
  prefix, scoped render node, and an Apps tile. Existing games, kernel,
  launcher, and OTA policies do not change. Front-audio route is inherited
  only from the known exact firmware ALSA/PipeWire configuration.

## Blocking CPU finding
Copying the released RGDS runtime to this target is **not safe**: Cortex-A53
emulation with actual Beta86 libraries reproduces SIGILL in bubblewrap and
the WPE worker. The same binaries start with QEMU max. The native owner
and isolated existing Java metadata runtime pass on Cortex-A53. Dynamic
dependency resolution alone is insufficient. Do not compose or release
the audit root as a usable app.

The next candidate must use the pinned Buildroot WPE/WebKit 2.50.5 source
and generic ARMv8-A closure. The local runtime-armv8-a.defconfig excludes
kernel, bootloader and emulator rebuilds; build-generic-runtime.sh builds
the userspace closure, WPE worker and direct audio worker. Keep sandboxing
enabled and the device system graphics libraries unchanged.

Debian Trixie's WPE 2.48.3 official binary is not a release substitute;
the Debian security tracker explicitly lists it as not security-supported.
It may be used only for isolated offline ABI experiments; no old engine
is to be released as the network player.

## Generic runtime status (2026-12-31)
- Pinned WPE 2.50.5, GStreamer, FFmpeg, SDL2, ALSA, generic helpers and
  glib-networking completed in the ARMv8-A Buildroot configuration.
- Exact Beta86 stage passed Cortex-A53 QEMU execution of the standalone owner,
  bwrap, setpriv, xdg-dbus-proxy, WPE worker, audio worker and Java, and
  loader dependency checks for WPE web/network and GStreamer scanner.
- Test-only native AAC fixture decoded real PCM. Pause, resume, seek and
  gain 100%/50% passed (samples 52800/0/52800/48000; two flushes).
- Generic GStreamer VP8 decoder returned 40 actual RGB frames (20 red,
  20 blue), compared against synthetic local video. This is a codec check,
  not proof of WPE rendering or the physical Adreno GPU.
- GIO OpenSSL TLS backend validated the exact Beta86 CA bundle and a
  non-media HTTPS HEAD to example.com returned 200. The staged WPE
  sandbox's networking path is a separate check.
- Generated Apps tile handles rollback to an old slot with no launcher;
  an existing unrelated tile is not overwritten. Synthetic test passed.
- Physical display/input/audio and long-running YouTube playback remain
  device tests; no claim of hardware verification or public OTA.

## Private test image
- Exact Beta86 original file inventory compared against the candidate.
  No missing files; only group/passwd/shadow and rcS registration hook
  changed. Added paths are the isolated Tube runtime, launcher, and helpers.
- Root A is 701825024 bytes within a 1 GiB slot. Root B is the exact
  original Beta86 squashfs; FAT16 boot, GPT, payload readback, and gzip
  decompression/hash verified.
- Image SHA-256: 2597269429192e1c0b8d3c045deb7ffccbd3f8459ac972196e3e895e3a66c1d7.
- Full-system Cortex-A53 QA with a separate Debian kernel and ext4
  virtual disk reached WebKit's sandboxed web subprocess; the headless
  guest has no Adreno DRM render node or software Mesa driver, so EGL
  initialization failed before WPE could export frames. This is not a
  passing browser display test, and is not evidence of physical target
  GPU failure. Sandbox remained enabled.
- Do not flash over a working SD card. Use a separate card and
  Raspberry Pi Imager custom image. Launch Tube-AIO (BananaOS) from Apps.
  Check both displays, physical input, live video and speaker/headphone
  audio, exit/reopen and Wi-Fi. No OTA/public distribution of this trial.

## Remaining
Physical device boot, Adreno display, sandboxed network playback, audio and input require an actual Duo Lite before any public OTA.
