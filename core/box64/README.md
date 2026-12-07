# Box64 integration boundary

Box64 is the sole planned CPU translation engine for the initial PC Game x86-64 path. It translates x86-64 Linux user-space instructions to ARM64; it is not itself a Windows compatibility layer.

## Initial scope

- Target Android ABI: `arm64-v8a`.
- Build and package a reviewed Box64 revision as a separate runtime payload.
- Pair it with the exact x86-64 glibc userspace libraries expected by the selected Wine build.
- Launch the x86-64 Wine loader through a controlled native process interface.
- Apply validated per-container environment profiles.
- Track process lifetime, signals, file descriptors, exit status, and logs.

## Explicit exclusions

Do not bundle Box86, FEX, or ARM64EC in the initial profile. The first milestone targets 64-bit Windows applications only; 32-bit application support requires a separately designed and tested compatibility path.

## Status

This repository currently defines the integration boundary only. It does not yet execute Box64 or launch Windows programs. A pinned source revision, Android NDK build, runtime packaging, and on-device validation are still required. Preserve upstream license and copyright notices.
