#!/usr/bin/env bash
# Exact ARM64 PCM module and local null-sink test, no hardware or global ALSA changes.
set -Eeuo pipefail
[[ $# == 3 && $(id -u) != 0 ]]
repo=$(realpath "$1"); work=$(realpath "$2"); out=$(realpath "$3")
staging="$out/host/aarch64-buildroot-linux-gnu/sysroot"; private="$work/private-runtime-stage/runtime"
cxx="$out/host/bin/aarch64-linux-g++"; strip="$out/host/bin/aarch64-linux-strip"
export PATH="$out/host/bin:$PATH" PKG_CONFIG_SYSROOT_DIR="$staging"
export PKG_CONFIG_LIBDIR="$staging/usr/lib/pkgconfig:$staging/usr/share/pkgconfig"
pkg-config --modversion alsa
[[ $(realpath "$("$cxx" -print-sysroot)") == "$(realpath "$staging")" ]]
mkdir -p "$private/lib/alsa-lib"
module="$private/lib/alsa-lib/libasound_module_pcm_tubeprivate.so"; test ! -e "$module"
"$cxx" -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -DPIC -shared $(pkg-config --cflags alsa) "$repo/banana/native/pcm_tubeprivate.cpp" $(pkg-config --libs alsa) -o "$module"
"$strip" --strip-unneeded "$module"
readelf -h -d --version-info "$module" > "$work/evidence/rgds-pcm-module-abi.txt"
readelf -h "$module" | grep AArch64
readelf -Ws "$module" | grep '_snd_pcm_tubeprivate_open'
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror $(pkg-config --cflags alsa) "$repo/banana/tests/alsa_module_test.cpp" $(pkg-config --libs alsa) -o "$work/rgds-alsa-module-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-alsa-module-test" "$module" | tee "$work/evidence/rgds-pcm-null-probe.txt"
grep -q '^TUBE_ALSA_EXTERNAL_MODULE_OK' "$work/evidence/rgds-pcm-null-probe.txt"
sha256sum "$module" > "$work/evidence/rgds-pcm-module.sha256"
echo 'PASS exact RGDS PCM module + offline ARM64 scoped ALSA null fixture; physical mixer not tested.'
# The real UI controller and pre-game paced service also link against this exact target SDK.
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror "$repo/banana/tests/game_panel_controller_test.cpp" -o "$work/rgds-game-panel-controller-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-game-panel-controller-test" | tee "$work/evidence/rgds-game-panel-controller-probe.txt"
grep -q '^TUBE_GAME_PANEL_CONTROLLER_OK' "$work/evidence/rgds-game-panel-controller-probe.txt"
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror -DTUBE_ALSA_NULL $(pkg-config --cflags alsa) "$repo/banana/tests/audio_service_worker_test.cpp" $(pkg-config --libs alsa) -o "$work/rgds-audio-worker-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-audio-worker-test" | tee "$work/evidence/rgds-audio-worker-probe.txt"
grep -q '^TUBE_AUDIO_WORKER_OK' "$work/evidence/rgds-audio-worker-probe.txt"
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror "$repo/banana/tests/scoped_audio_config_test.cpp" -o "$work/rgds-scoped-audio-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-scoped-audio-test" | tee "$work/evidence/rgds-scoped-audio-probe.txt"
grep -q '^TUBE_SCOPED_PCM_PROFILE_OK' "$work/evidence/rgds-scoped-audio-probe.txt"
# After-fork scope preparation and actual private audio client fixture.
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror "$repo/banana/tests/game_launch_gate_test.cpp" -o "$work/rgds-game-launch-gate-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-game-launch-gate-test" | tee "$work/evidence/rgds-game-launch-gate-probe.txt"
grep -q '^TUBE_GAME_LAUNCH_GATE_OK' "$work/evidence/rgds-game-launch-gate-probe.txt"
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror "$repo/banana/tests/rgds_game_launch_owner_test.cpp" -o "$work/rgds-game-launch-owner-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-game-launch-owner-test" | tee "$work/evidence/rgds-game-launch-owner-probe.txt"
grep -q '^TUBE_RGDS_GAME_LAUNCH_OWNER_OK' "$work/evidence/rgds-game-launch-owner-probe.txt"
"$cxx" -std=c++17 -O2 -pthread -Wall -Wextra -Werror "$repo/banana/tests/runtime_profile_test.cpp" -o "$work/rgds-runtime-profile-test"
qemu-aarch64 -L "$staging" -E "LD_LIBRARY_PATH=$private/lib" "$work/rgds-runtime-profile-test" | tee "$work/evidence/rgds-runtime-profile-probe.txt"
grep -q '^TUBE_RUNTIME_PROFILE_CONTRACT_OK' "$work/evidence/rgds-runtime-profile-probe.txt"
