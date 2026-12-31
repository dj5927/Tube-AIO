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

## Remaining
Complete the generic userspace build, qualify every shipped helper and
worker on Cortex-A53 with actual Beta86 libraries and local synthetic
media. Rebuild the private ALSA plugin and retain the RGDS Java/metadata
logic. Then create a new private SD image with an original Beta86 root B.
Physical device boot, actual Adreno display, userspace sandbox, audio and
network playback must be checked before any public OTA.