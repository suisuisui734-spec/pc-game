# Architecture

## Minimal initial execution path

Android UI -> Container service -> Runtime manager -> Wine x86-64 -> Box64 on ARM64 -> Android system Vulkan/vendor driver where supported -> display surface.

Box64 handles x86-64 Linux userspace instruction translation; Wine provides Windows API compatibility. The matching x86-64 glibc libraries and minimal root filesystem are part of the separately installed runtime payload.

## APK boundary

The APK contains Android UI, Kotlin/JNI bridge, native host probing, and management logic only. It must not bundle Box64 binaries, Wine/Proton, rootfs archives, game files, or GPU driver packages.

## Required initial components

1. Box64 for Android arm64-v8a.
2. One x86-64 Wine runtime (not Wine and Proton side-by-side).
3. The matching x86-64 glibc userspace libraries and minimal rootfs.
4. Container metadata and on-demand Wine-prefix creation.
5. Android system Vulkan/vendor driver discovery; no bundled Mali/Turnip driver.

Audio and input should use Android/native platform integration rather than shipping duplicate service stacks.

## Deferred optional components

DXVK, VKD3D-Proton, and D8VK are separate opt-in packages. Proton as an alternate runtime, 32-bit Windows support, Box86, ARM64EC, FEX, and additional graphics stacks are out of the initial profile.

## Engineering boundaries

- UI does not own native process handles.
- Container metadata is separate from runtime payload files.
- Runtime installation is transactional and content-verified.
- Native code exposes narrow JNI methods; long-running work must not run on the UI thread.
- GPU capability is discovered from Vulkan rather than guessed from SoC names.
- Runtime versions and manifests are immutable/versioned; never activate a payload based on filename alone.

## Complexity and critical cases

- Keyed container lookup: expected O(1); serialization: O(n).
- Runtime digest verification: O(total bytes); extraction: O(files + bytes).
- Critical cases: interrupted downloads, corrupt archives, path traversal, insufficient storage, concurrent prefix access, and process cleanup after Activity recreation.

Large runtime payloads stay outside the APK. This repository currently documents the architecture; it does not yet contain production runtime binaries or a working Windows game launcher.
