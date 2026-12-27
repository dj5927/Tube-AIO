# RG DS owner preflight (source-only)

This pure verification contract compares a firmware pin with independently observed kernel mapping parameters and a unique read-only squashfs mount identity. It rejects unverified or mismatched mapping, writable or executable-disabled mounts, missing nosuid/nodev, nested/stacked mounts and wrong filesystems. Tests use synthetic observations only.

No SD-side receipt is trusted. This is not a supervisor, actual dm-verity mount implementation or installation. The trusted firmware supervisor must collect the parameters itself, hold the verified mount through the session, verify dedicated nonroot directories and sandbox/ABI prerequisites, and revoke on failure. A full .42 trial kernel/rootfs build and physical verification remain necessary. Default RGDS launcher unchanged.
