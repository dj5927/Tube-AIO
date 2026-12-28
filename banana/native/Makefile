CXX ?= g++
PKGS := sdl2 wpe-webkit-2.0 wpebackend-fdo-1.0 wayland-server gbm libdrm
CXXFLAGS += -std=c++17 -O2 -Wall -Wextra
.PHONY: all clean
all: tube-rgds-wpe

tube-rgds-wpe: rgds_wpe.cpp frame_mailbox.hpp lower_ipc.hpp frame_pacer.hpp wpe_audio_scope.hpp
	$(CXX) $(CXXFLAGS) $$(pkg-config --cflags $(PKGS)) $< -o $@ $$(pkg-config --libs $(PKGS)) -pthread

clean:
	rm -f tube-rgds-wpe
