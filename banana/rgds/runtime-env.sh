#!/bin/sh
# Source only inside a dedicated, verified, nonroot app launch.
# This file cannot provision a runtime or alter the system.
set -eu
TUBE_RUNTIME=/run/banana/tube-runtime
test "$(id -u)" -ne 0 || { echo 'Tube requires nonroot runtime' >&2; exit 1; }
test -z "${WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS+x}" || { echo 'Tube refuses WebKit sandbox override' >&2; exit 1; }
test -x "$TUBE_RUNTIME/libexec/wpe-webkit-2.0/WPEWebProcess"
test -x "$TUBE_RUNTIME/libexec/wpe-webkit-2.0/WPENetworkProcess"
test -x /usr/bin/bwrap && test ! -u /usr/bin/bwrap
test -x /usr/bin/xdg-dbus-proxy
test -d "$TUBE_RUNTIME/lib/gstreamer-1.0"
test -x "$TUBE_RUNTIME/libexec/gstreamer-1.0/gst-plugin-scanner"
test -n "${XDG_RUNTIME_DIR:-}" && test -d "$XDG_RUNTIME_DIR" && test -O "$XDG_RUNTIME_DIR"
export LD_LIBRARY_PATH="$TUBE_RUNTIME/lib"
export GST_PLUGIN_SYSTEM_PATH_1_0="$TUBE_RUNTIME/lib/gstreamer-1.0"
export GST_PLUGIN_PATH_1_0="$TUBE_RUNTIME/lib/gstreamer-1.0"
export GST_PLUGIN_SCANNER="$TUBE_RUNTIME/libexec/gstreamer-1.0/gst-plugin-scanner"
export GST_REGISTRY_1_0="$XDG_RUNTIME_DIR/gst-registry.bin"
export GIO_MODULE_DIR="$TUBE_RUNTIME/lib/gio/modules"
# No WEBKIT_EXEC_PATH: upstream release builds ignore it.
