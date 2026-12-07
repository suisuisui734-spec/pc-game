# Proton integration contract

## Architecture decision

- Android host: arm64-v8a.
- CPU translator: Box64 built for Android ARM64.
- Compatibility layer: Proton x86-64 Linux userspace.
- Windows target: x86-64 initially.
- Linux userspace: matching x86-64 glibc rootfs.
- Graphics: the selected Proton build's matching DXVK/VKD3D-Proton components through Android system Vulkan and the vendor driver.

Proton is the only Windows compatibility layer in PC Game. It is Wine plus game-focused components. The project must use one coherent Proton redistributable build rather than mixing unrelated Wine and graphics DLL versions.

Do not use an ARM64-targeted Proton build for this execution path: it does not provide the x86-64 Linux userspace binaries that Box64 is intended to translate.

## Build and launcher contract

Build the upstream Proton redistributable on its supported x86-64 Linux build environment. Pin the Proton release and every submodule revision. Preserve all notices and source obligations.

Do not copy Steam proprietary files or assume Steam client services exist. The Android launcher must explicitly provide and validate Proton's expected compatibility environment, prefix path, game path, runtime paths, environment variables, and process lifecycle.

A Proton release that compiles on Linux is not automatically Android-compatible. Acceptance requires Box64 execution, dynamic dependency resolution in the matching glibc rootfs, prefix creation, process startup, Vulkan capability checks, and actual rendering on Android hardware.

## Runtime and APK size

Bundle the complete versioned Proton payload in APK assets only after measuring compressed size and installed footprint. Do not replace missing payload files with empty archives or placeholder binaries. Keep runtime hidden from UI and report unavailable until payload and bootstrap are verified.

## Required tests

- Verify manifest and every SHA-256 digest.
- Reject path traversal, absolute paths, unsafe symlinks, and device nodes.
- Simulate interrupted extraction and confirm atomic rollback.
- Run Box64 against the pinned Proton launcher and resolve all x86-64 shared libraries.
- Create isolated per-game prefixes and prevent concurrent mutation of one prefix.
- Validate Vulkan capabilities before enabling DXVK/VKD3D-Proton.
- Confirm child processes are reaped and logs are bounded and rotated.
