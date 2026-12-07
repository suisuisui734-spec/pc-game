# Architecture

## Target execution pipeline

Android UI -> RuntimeBootstrap -> per-game Proton prefix -> Proton launcher (x86-64 Linux) -> Box64 (Android ARM64) -> Proton Wine x86-64 -> Android system Vulkan/vendor driver -> display surface.

Proton is the sole Windows compatibility layer. We do not ship a separate standalone Wine runtime as a second user-selectable option. Proton integrates its Wine build and game-focused graphics components; do not mix unrelated Wine, DXVK, or VKD3D-Proton builds.

Box64 remains the CPU translation layer. It executes x86-64 Linux userspace binaries through ARM64 translation. The x86-64 glibc userspace must match the pinned Proton build. An ARM64-targeted Proton build is not the intended path for this Box64 x86-64 userspace design.

## Bundled APK target

The intended APK contains Box64 ARM64, a pinned x86-64 Proton redistributable, matching x86-64 glibc userspace/rootfs, a versioned manifest, SHA-256 digests, and upstream notices.

Bootstrap verifies the manifest, rejects unsafe archive paths and links, extracts into app-private staging storage, verifies files, then atomically activates the runtime. It must recover from interrupted extraction. Runtime management remains internal; no Runtime tab is exposed.

## Android graphics

Use Android system Vulkan and the device vendor driver. Query actual Vulkan extensions and features; do not infer support from the chipset name. Do not bundle Turnip for Mali. Proton's matching DXVK/VKD3D-Proton components must be validated against the Android Vulkan implementation. A Vulkan loader being present does not prove game rendering works.

## Current implementation status

The repository has a Box64 build script and the current Android workflow contains a Box64 build step. The prior successful workflow run 53 was triggered before that workflow step was added, so it did not validate Box64. No Proton payload, matching glibc rootfs, manifest, safe extraction/bootstrap, prefix manager, Vulkan rendering bridge, or Windows process launcher is validated. The current APK must not claim Windows game support.

## Integration sequence

1. Pin Proton release and every submodule revision.
2. Build x86-64 Proton redistributable on its supported x86-64 Linux build host.
3. Build Box64 for Android arm64-v8a and validate execution of the exact Proton binaries.
4. Construct matching x86-64 glibc userspace and verify dynamic dependencies.
5. Package the complete payload into APK assets and measure compressed/installed size.
6. Implement transactional bootstrap, per-game prefix creation, environment setup, process supervision, logs, and cleanup.
7. Integrate Android Vulkan surface/presentation and validate on Mali hardware.
8. Test on ARM64 Android devices before enabling game launch.

## Engineering boundaries

- UI does not own native process handles; a lifecycle-aware service owns launch supervision.
- Container metadata and per-game prefixes are separate from immutable runtime payloads.
- Keyed container lookup is expected O(1); serialization is O(n).
- Payload verification is O(total bytes); extraction is O(files + bytes).
- Critical cases: low storage, interrupted extraction, corrupt payload, path traversal, ABI mismatch, concurrent bootstrap, Vulkan feature gaps, process leaks, Activity recreation, and prefix corruption.
