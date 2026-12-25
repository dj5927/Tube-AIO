# ARM64 native compile/isolated synthetic frame certification only, no release packaging.
FROM debian:trixie-slim
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates file build-essential pkg-config python3 libsdl2-dev libwpewebkit-2.0-dev \
    libwpebackend-fdo-1.0-dev libwayland-dev gstreamer1.0-plugins-base \
    libegl-mesa0 libgl1-mesa-dri fonts-dejavu-core dbus-daemon \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /work
COPY banana/ /work/banana/
RUN PYTHONPATH=banana python3 -m unittest discover -s banana/tests -v \
 && g++ -std=c++17 -Wall -Wextra -Werror banana/tests/audio_mix_test.cpp -o /tmp/tube-mix-test \
 && /tmp/tube-mix-test \
 && g++ -std=c++17 -pthread -Wall -Wextra -Werror banana/tests/mix_bus_test.cpp -o /tmp/tube-mix-bus-test \
 && /tmp/tube-mix-bus-test
RUN make -C banana/native \
 && file banana/native/tube-rgds-wpe \
 && readelf -h banana/native/tube-rgds-wpe | grep AArch64 \
 && ldd banana/native/tube-rgds-wpe
RUN useradd --create-home --uid 1000 tubeqa
USER 1000:1000
