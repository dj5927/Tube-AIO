# RG DS in-game YouTube button source review

Baseline: `dj5927/BananaLinux@68c50cf057f88a7c596839e26c0acea32e3a907c`.

- `ui/src/settings.h`: Git blob `7ec77aff1169db09e0af37503e899c7cca13740c`
- `ui/src/settings_gamepanel.cpp`: Git blob `20f877641def0ccf586d4f2340375151e77f2342`
- `ui/src/main.cpp`: Git blob `65a057ed0b60193d3248b14d39c43176e860883b`

The patch applies to exactly the first two baseline files. It adds a dedicated
YouTube touch target below the current five/six command tiles, keeping their
coordinates and actions unchanged. It is displayed on the lower normal game
page only, never on the keyboard, achievement list, save-state view or
companion pages. A release in that target without a matching press yields no
action. The feature flag resets on each game open/close and starts false.

**This is an intentionally disabled UI source candidate, not a firmware
patch applied to the user's RG DS.** The owner of the existing gamePanel loop
must call `gameTubeOffer(true)` only after actual runtime/PCM/session
qualification, verified upper-only lease, lower touch availability,
and no menu/modal/companion conflict. The real input handler (not
`/run/banana/panel-tap` debug injection) must route `G_TUBE` to the native
controller; it is never an emulator command. The UI owner owns the display
and should take the mailbox frame only after a successful present flip, with
zero upper-screen damage. Closing restores the game page, and F/menu,
sleep/resume, game exit or profile loss revoke the session. The runtime is
still absent on the target, so leave the flag false.

Initial eligible source path: single-screen RetroArch/BananaFront games
already using the RG DS `gamePanel` with the top DRM lease. Standalone
emulators cannot be claimed supported until their launcher actually exposes
a comparable single-screen ownership and scoped audio route. For NDS and
other dual-screen games no launch offer is allowed.

Verification so far: exact baseline blob hashes and `git apply --check`
on original sources, then applied only to an isolated review directory.
Actual RG DS UI compilation and physical interaction remain pending.
