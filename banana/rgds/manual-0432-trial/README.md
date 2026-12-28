# Tube-AIO RG DS / Plus 0.8.0.43.2 local startup diagnostic trial

Reported startup output: Mesa could not create /root/.cache (read-only filesystem), followed by SDL CRTC restore errors. The latter come from KMSDRM_DestroySurfaces, so the first fatal startup failure is not yet known. The native standalone owner now uses /run/banana/tube-owner-cache, checked root-private 0700, with an 8 MiB Mesa cache limit and clean environment. The nonroot browser remains isolated and its verified runtime pin unchanged. Native startup diagnostics log display count, SDL/window/renderer/texture, profile, host/audio/video/worker stages through the existing game.log. The exact code is ec5fa161fb4ea133fd4e2c2b25c66979f8acc3d7. Five wrapper tests passed and ARM64 linking and dependency resolution passed.

## Installation (not a public online OTA)

1. If currently using 0.8.0.43.1, use Previous version to return to 0.8.0.43 first. Confirm 0.8.0.43 is running. This preserves the known good 0.8.0.43 fallback slot.
2. Keep the previously copied banana/tube-runtime directory. No SD format is needed.
3. Copy only the .update.tar for the correct board into banana/updates, without extracting. Allow at least 1.5 GiB free while applying.
4. Select 0.8.0.43.2 in local System Update and reboot, then launch Tube-AIO from Apps.
5. If it closes, save banana/logs/game.log before launching another game/app. It contains the new stage diagnostics. Previous version returns to whichever system was active before installing .43.2; if step 1 was followed, it returns to .43. 
6. Both packages contain the complete rootfs, not a delta. Direct .43→.43.2 local list/apply/rollback regular-file fixtures passed for both boards. No physical boot or YouTube playback is claimed. No public release/feed changed.

Only the app wrapper, owner binary and version differ from .43.1; kernel, DTBs, runtime pin and remaining payloads are unchanged. Compare the attached SHA256SUMS files.
