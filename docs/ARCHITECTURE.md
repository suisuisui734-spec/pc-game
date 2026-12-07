# Architecture

## Intended execution path

Android UI -> Internal runtime bootstrap -> Per-game container/prefix -> Wine x86-64 -> Box64 on ARM64 -> Android system Vulkan/vendor driver where supported -> display surface.

Box64 translates x86-64 Linux userspace instructions to ARM64. Wine provides Windows API compatibility. The x86-64 glibc rootfs must match the exact Wine and Box64 runtime build.

## APK packaging target

The intended distribution bundles Box64 ARM64, Wine x86-64, and the matching x86-64 glibc rootfs as APK assets. On first launch, an internal bootstrap verifies the packaged manifest and digests, safely extracts payloads into app-private storage, and atomically activates the runtime. Runtime management is not exposed as a separate UI tab.

## Current implementation status

The current APK/repository does not yet contain those runtime binaries or a validated manifest. The internal runtime bootstrap and Windows process launch path are not implemented. The UI must continue to report this accurately; removing the Runtime tab does not mean runtime integration is complete.

## Required components

1. Box64 built for Android arm64-v8a.
2. One compatible x86-64 Wine runtime.
3. Matching x86-64 glibc userspace libraries and root filesystem.
4. Internal runtime verification, extraction, activation, and rollback.
5. Container metadata and on-demand Wine-prefix creation.
6. Android system Vulkan/vendor driver discovery; no bundled Mali/Turnip driver.

## Deferred optional components

DXVK, VKD3D-Proton, and D8VK are opt-in. Proton as a second default runtime, 32-bit Windows support, Box86, ARM64EC, and FEX are outside the initial profile.

## Engineering boundaries

- UI does not own native process handles.
- Container metadata is separate from runtime payload files.
- Runtime extraction and activation are transactional and content-verified.
- Native code exposes narrow JNI methods; long-running work must not run on the UI thread.
- GPU capability is discovered from Vulkan rather than guessed from SoC names.
- Runtime versions and manifests are immutable and versioned.

## Complexity and critical cases

- Keyed container lookup: expected O(1); serialization: O(n).
- Runtime digest verification: O(total payload bytes); extraction: O(files + bytes).
- Critical cases: insufficient APK/install storage, interrupted first-launch extraction, corrupt assets, path traversal, incompatible ABI/build pairs, concurrent bootstrap, and process cleanup after Activity recreation.
