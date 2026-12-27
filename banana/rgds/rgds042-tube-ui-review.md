# RG DS 0.8.0.42 follow-up source review
Exact Korean source tip feature/rgds-042-memory-peel-player
58bb93ac485114e29ae2a55a88e1dd088d88d2a5 (Default compressed memory on for RG DS Plus).
- settings.h cda0bb8fc4fcbad20005e1cef7a6f99fe2cd303a
- settings_gamepanel.cpp b45b7e6f99fc5f21f93db4a504308a0351206670
- main.cpp c866e70fc71fbc51f37f099288ab65daa79837b7
- kms.h 4d5c036cbe5ce1952470031d28269e2cbd036b83
- colors.h 9bd15efad331318184ec2b390ead25422caf4e43
- Buildroot defconfig 37e54a245ebef17eedc419bd399bce9d24ea7968, external.mk fc25bf53c4c4b489ad99245c6dafe43ff58ec08b, kernel fragment e907cd4c40849384c4828b0dafe00fdaf67c7255.

.42 reserves game panel hit 6 for its virtual mouse and has extra SA actions, so the old baseline patch is NOT applicable. New review patch appends G_TUBE at the enum end, reserves hit 7, retains existing mouse/keyboard and main commands, does not appear on states or companion or non-eligible panels, requires matching press/release, disabled at open and close. It is still source review only; the UI owner may set offer only after actual runtime, game lease, display and scoped PCM prerequisites are verified. No calls enabled, no change in BananaLinux repo, no OTA.

Exact source blobs verified. Both .42 UI review patch and existing optional sandbox support review patch pass git apply --check against the .42 source bytes. The existing RGDS adapter instantiated with real .42 banana::Display and banana::Damage compiles under g++ -std=c++17 -Wall -Wextra -Werror -fsyntax-only. Actual full firmware UI build, real hardware lower touch/flip, kernel capability and audio route have not been verified.

Exact private target stage 52156260010 and native host 52156260041 succeeded; 122 original ELF entries, no unresolved private dependency, nine build-path RPATHs removed only from private copies and dynamic dependencies/symbol versions verified after strip, 203218006 bytes staged (includes app). The SDK and firmware remain untouched. No compiled runtime artifact has been publicly distributed; Buildroot and toolchain legal warnings, nonroot runtime provisioning, system ABI, sandbox startup and real device tests remain.
