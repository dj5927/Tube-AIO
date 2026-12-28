# ARM64 native compile/isolated synthetic frame certification only, no release packaging.
FROM debian:trixie-slim
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates file build-essential pkg-config python3 libsdl2-dev libwpewebkit-2.0-dev \
    libwpebackend-fdo-1.0-dev libwayland-dev libgbm-dev libdrm-dev gstreamer1.0-plugins-base gstreamer1.0-plugins-good gstreamer1.0-libav ffmpeg \
    libegl-mesa0 libgl1-mesa-dri fonts-dejavu-core dbus-daemon util-linux libasound2-dev \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /work
COPY banana/ /work/banana/
RUN PYTHONPATH=banana python3 -m unittest discover -s banana/tests -v \
 && g++ -std=c++17 -Wall -Wextra -Werror banana/tests/audio_mix_test.cpp -o /tmp/tube-mix-test \
 && /tmp/tube-mix-test \
 && g++ -std=c++17 -pthread -Wall -Wextra -Werror banana/tests/mix_bus_test.cpp -o /tmp/tube-mix-bus-test \
 && /tmp/tube-mix-bus-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/frame_mailbox_test.cpp -o /tmp/tube-lower-mailbox-test \
 && /tmp/tube-lower-mailbox-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/lower_ipc_test.cpp -o /tmp/tube-lower-ipc-test \
 && /tmp/tube-lower-ipc-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/rgds_lower_adapter_test.cpp -o /tmp/tube-rgds-adapter-test \
 && /tmp/tube-rgds-adapter-test \
 && g++ -std=c++17 -O2 -Wall -Wextra -Werror banana/tests/native_control_test.cpp -o /tmp/tube-native-control-test \
 && /tmp/tube-native-control-test \
 && PYTHONPATH=banana python3 banana/tests/native_control_smoke.py /tmp/tube-native-control-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/game_panel_controller_test.cpp -o /tmp/tube-gamepanel-test \
 && /tmp/tube-gamepanel-test
RUN make -C banana/native \
 && file banana/native/tube-rgds-wpe \
 && readelf -h banana/native/tube-rgds-wpe | grep AArch64 \
 && ldd banana/native/tube-rgds-wpe
# Generated silent 160x120 VP8 clip; no external source footage or audio.
RUN ffmpeg -hide_banner -loglevel error -f lavfi -i 'color=c=red:s=160x120:r=12:d=2' \
    -f lavfi -i 'color=c=blue:s=160x120:r=12:d=2' -filter_complex '[0:v][1:v]concat=n=2:v=1:a=0' \
    -an -c:v libvpx -pix_fmt yuv420p -y banana/ci/silent-fixture.webm \
 && ffprobe -v error -show_entries stream=codec_type,codec_name,width,height -of compact banana/ci/silent-fixture.webm
RUN useradd --create-home --uid 1000 tubeqa
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/lower_owner_test.cpp -o /tmp/tube-lower-owner-test \
 && /tmp/tube-lower-owner-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror -DTUBE_ALSA_NULL banana/tests/audio_broker_test.cpp -lasound -o /tmp/tube-audio-broker-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror -DTUBE_ALSA_NULL banana/tests/audio_credit_test.cpp -lasound -o /tmp/tube-audio-credit-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/alsa_client_test.cpp -lasound -o /tmp/tube-alsa-client-test
RUN g++ -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -DPIC -shared banana/native/pcm_tubeprivate.cpp -lasound -o /tmp/libasound_module_pcm_tubeprivate.so \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/alsa_module_test.cpp -lasound -o /tmp/tube-alsa-module-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror -DTUBE_ALSA_NULL banana/tests/audio_service_test.cpp -lasound -o /tmp/tube-audio-service-test \
 && g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror -DTUBE_ALSA_NULL banana/tests/audio_service_worker_test.cpp -lasound -o /tmp/tube-audio-service-worker-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/scoped_audio_config_test.cpp -o /tmp/tube-scoped-audio-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/game_launch_gate_test.cpp -o /tmp/tube-game-launch-gate-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/rgds_game_launch_owner_test.cpp -o /tmp/tube-rgds-launch-owner-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/preview_host_test.cpp -o /tmp/tube-preview-host-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror banana/tests/runtime_profile_test.cpp -o /tmp/tube-runtime-profile-test
RUN g++ -std=c++17 -O2 -pthread -Wall -Wextra -Werror $(pkg-config --cflags sdl2 alsa) banana/native/standalone_owner.cpp $(pkg-config --libs sdl2 alsa) -o /tmp/tube-standalone-owner
USER 1000:1000
RUN /tmp/tube-runtime-profile-test
RUN /tmp/tube-preview-host-test /work/banana/preview.py
RUN /tmp/tube-rgds-launch-owner-test
RUN /tmp/tube-game-launch-gate-test
RUN /tmp/tube-scoped-audio-test && /tmp/tube-lower-owner-test && /tmp/tube-audio-broker-test && /tmp/tube-audio-credit-test && /tmp/tube-alsa-client-test \
 && /tmp/tube-alsa-module-test /tmp/libasound_module_pcm_tubeprivate.so \
 && /tmp/tube-audio-service-test && /tmp/tube-audio-service-worker-test
