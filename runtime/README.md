# Bundled runtime target

PC Game's intended distribution is a self-contained APK for ARM64 Android. The runtime manager is internal and has no user-facing Runtime tab.

## Required payload

| Component | Runtime architecture | Packaging target |
|---|---|---|
| Box64 | Android ARM64 (arm64-v8a) | APK assets, extracted to app-private native storage |
| Wine | Linux x86-64 | APK assets, extracted to app-private runtime storage |
| glibc rootfs | Linux x86-64 | APK assets, extracted to app-private runtime storage |

The runtime must be a mutually compatible, pinned set. The application must verify a signed/versioned manifest and SHA-256 digests before activation. Extraction must reject path traversal, unsafe links, and device nodes, use staging directories, and activate atomically. Runtime initialization and extraction must run off the UI thread.

## Current repository status

The APK does **not** yet contain Box64, Wine, or the x86-64 rootfs binaries. The current repository has no validated payload, pinned compatible runtime release, or payload checksums. The application therefore must not report the runtime as installed or attempt to launch Windows programs.

The next integration milestone is to pin compatible upstream revisions, build/package their licensed binaries for the target, add their actual assets to the APK build, implement verified extraction/bootstrap, and test on ARM64 Android hardware. APK size and Play distribution limits must be evaluated after measuring the real payload.

## Initial exclusions

- Box86, ARM64EC, and FEX.
- Turnip for Mali devices; use the Android vendor graphics driver.
- Game files and pre-created Wine prefixes.
- DXVK, VKD3D-Proton, and D8VK are optional later additions, not part of the minimal runtime.
- No proprietary binaries or protected components may be copied without redistribution rights.

Preserve all upstream license and copyright notices. Runtime components remain separate from user game data and Wine prefixes.
