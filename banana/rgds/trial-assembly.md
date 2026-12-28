# RG DS / RG DS+ local trial assembly gates

The assembly script is for **local regular-file test artifacts only**. It pins the
two exact .42 base squashfs inputs, never changes a device, never invokes an
OTA installer, and does not create a publicly distributable image. The actual
local runtime and helpers must finish first. Keep their build receipts and
source archives; do not substitute evidence-only hosted artifacts.

Inputs: exact base rootfs, clean matching Tube-AIO Linux source, local verified
WPE runtime and receipt, compiled .42 patched UI, exact patched boot scripts,
locally built helpers and Buildroot config/mkusers, and the 40 matching rebuilt
kernel modules. The output must be a new directory. The script checks regular-file
verity, ELF dependencies, readback, and the existing 512 MiB A/B slot size.
It does not yet produce a bootable card. The kernel boot payload must preserve
the base release's LZ4 Image format and exact board DTBs.

## Physical test acceptance (spare SD, not current user data)

- Boot both model variants; verify normal menu, sound, sleep, and existing
  games first. Runtime must qualify asynchronously; distinguish the Apps tile
  from an actual successful launch. Missing image/tree must fail without
  modifying saves or locking the menu.
- Open from Apps; upper video/lower browsing controls must work, and B/back
  must return to menu. Use an embeddable clip the tester owns. No unauthorized
  stream retrieval or automatic retry of an explicit provider refusal.
- Test a normal single-screen game; the game stays upper, lower video opens
  and closes, and game-only/video-only/both switch immediately. Dual-screen
  games and unsupported standalone emulators must not expose the new button.
- Create an album, close standalone, open in-game, reboot, and confirm it
  persists. Test shuffle, single-song repeat, mini-player, swipe and focus
  behavior. Expand/restore should preserve position; explicit close/reopen
  should start a fresh official player session for long-form, music and Shorts.
- Check the native-launched host's metadata availability: search/views/comments
  are implemented for an optional official Data API key, but the current native
  launch environment does not supply a credential. Do not claim these are
  enabled without an authorized restricted test key and actual installed-path
  proof; direct-link test remains independent.
- Measure frame delivery, latency and memory on both real devices; do not
  claim physical verification, user release or OTA until the tests pass.

## Local trial full-image verification (2026-12-28)

The application/runtime content of the local RG DS and RG DS+ trial was built
from `e57e4221f021591fc4586fe8ed61c01303d4d3c0`. The WPE WebKit 2.50.5
build completed all 8,305 Ninja tasks, with the SDK checkpoint and all five
post-SDK host/TLS/PCM/image/verity gates passing locally. The actual two base
rootfs assemblies passed ARM64 loader and squashfs readback gates, yielding
510554112 and 510590976 bytes respectively; both fit their original 512 MiB
slots. The verified common runtime is 76386304 bytes plus a 610304-byte hash
tree. These are local results, not physical-device tests.

For the private full-image trial, the previously released RGDS 0.7.26 full
images were used only as verified regular-file boot-layout templates. Their
compressed SHA-256 values were checked against the published release; the
bootloader sources, RKBin trees, and U-Boot configuration entries match the
0.8.0.42 release. The GPT layout matches the 0.8.0.42 genimage parameters:
64 MiB ESP at 16 MiB, 512 MiB A and B slots, first usable LBA 34. A fresh
64 MiB FAT was made with the 0.8.0.42 extlinux template, exact board DTB and
new LZ4 kernel. Only regular image files were updated, not disk devices. The
original GPT/loader prefix and backup GPT were byte-compared; the 0.8.0.42
GPT protection, root-PARTUUID binding, RPG and EasyCast seed tools were
used as-is. Boot file and A-root SHA-256 readback, empty B header, GPT
verification, compressed image integrity and runtime-sidecar ZIP checks
passed for both boards.

The private trial retains the normal first-boot-created data partition.
The common runtime squashfs and verity tree are separate SD-side files in
`banana/tube-runtime/`, to copy to the newly initialized BANANA data volume
before rebooting. This avoids changing partition sizes or introducing an
untested first-boot writer. Use a spare boot SD card, never the current data
card or internal storage. The kernel, player rendering, network, audio and
actual game coexistence still need physical-device verification. In the
current trial, official metadata API credentials have not been configured;
use a permitted embeddable video link for the first playback test. No public
binary or OTA has been released for this trial. Corresponding-source and
third-party notice review remains required for redistribution, including the
Buildroot legal-info warnings for the Buildroot source and host toolchain.
