# Exact WPE 2.50.5 / Buildroot 2026.02.3 trial ONLY; use in a fresh external
# tree after the stock runtime qualification completes. Never enable developer
# mode or disable sandbox for relocation. This is not applied to RGDS main.
# The dedicated path is created by a future trusted root-owned runtime manager.
TUBE_WPE_RUNTIME_PREFIX = /run/banana/tube-runtime
ifeq ($(BR2_PACKAGE_WPEWEBKIT),y)
WPEWEBKIT_CONF_OPTS += \
    -DLIB_INSTALL_DIR=$(TUBE_WPE_RUNTIME_PREFIX)/lib \
    -DLIBEXEC_INSTALL_DIR=$(TUBE_WPE_RUNTIME_PREFIX)/libexec/wpe-webkit-2.0 \
    -DCMAKE_INSTALL_DATADIR=$(TUBE_WPE_RUNTIME_PREFIX)/share \
    -DDEVELOPER_MODE=OFF
endif
