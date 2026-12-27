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
