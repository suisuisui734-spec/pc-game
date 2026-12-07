# Box64 integration boundary

Box64 is the primary x86-64 user-space translation engine on ARM64. Pin a reviewed upstream revision and preserve upstream license notices.

Integration stages:
- build and package Box64 for Android arm64-v8a;
- expose a controlled launcher interface from native core;
- apply per-game environment profiles;
- validate process creation, signals, file descriptors, and exit status on-device.

This branch does not yet execute Box64 or launch Windows programs.
