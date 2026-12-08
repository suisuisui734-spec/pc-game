# Bundled Proton runtime target

PC Game targets one internal compatibility stack: Proton x86-64 + Box64 ARM64. There is no Runtime tab and no standalone Wine selector.

## Pinned Proton baseline

The initial upstream baseline is ValveSoftware/Proton tag `proton-11.0-3`, commit `e78e12322b45bb31e95420a98d41e9aa13c2c07f`. Build the x86-64 redistributable from this exact source revision and its recursively pinned submodules. The official build flow uses the Proton SDK container and `make redist`; it is not a simple standalone Wine download. Do not substitute the ARM64/FEX build for the x86-64 Box64 path. See [the upstream build instructions](https://github.com/ValveSoftware/Proton).

## Required payload

| Component | Architecture | Purpose |
|---|---|---|
| Box64 | Android arm64-v8a | Translate x86-64 Linux userspace execution to ARM64 |
| Proton redistributable | Linux x86-64 | Windows compatibility, Proton Wine build and bundled components |
| glibc userspace/rootfs | Linux x86-64 | Dynamic loader and libraries required by the pinned Proton build |
| Runtime manifest | Architecture-neutral | Versions, file inventory, SHA-256 digests, licenses |

Proton's bundled graphics components, including DXVK and VKD3D-Proton where present, must remain version-matched to that Proton build. Do not overlay unrelated standalone copies.

## Packaging and bootstrap requirements

The final APK target bundles individual runtime payload files under assets/runtime/payload plus assets/runtime/manifest.json. RuntimeBootstrap copies files on an IO dispatcher into app-private staging storage, verifies declared sizes and SHA-256 digests, then atomically activates the directory with rollback. Relative paths are validated and files are copied individually rather than extracting an archive, avoiding archive symlink/device-node handling. A process-wide file lock serializes concurrent bootstrap attempts. The manifest is protected by the APK signature; per-file hashes detect incomplete or corrupted payloads.

The installed runtime consumes additional private storage. APK compressed size and installed size must both be measured; a complete Proton distribution may make the APK substantially larger than the current UI-only APK.

## Current status (not yet integrated)

RuntimeBootstrap is now implemented for manifest-driven, app-private installation. It copies individual APK assets into staging, checks sizes and SHA-256 digests, verifies executable bits, serializes installers with a file lock, and activates the directory by rename with rollback. The manifest and Proton payload are not present yet, so the bootstrap correctly reports PayloadMissing and does not mark the runtime ready. CI run 64 successfully built Box64 and packaged it in the APK, but the APK from that run predates RuntimeBootstrap. Do not mark runtime ready or launch games until Proton, matching glibc, bootstrap assets, and device execution tests pass.

## Compatibility scope

Initial target is x86-64 Windows games. 32-bit Windows games require a separately validated WoW64/32-bit dependency path and are not implied by this profile. Android system Vulkan and the Mali vendor driver are used; Turnip is not bundled or assumed.

## Licensing

Proton and each bundled subcomponent have individual license and redistribution obligations. Preserve upstream notices, source references, and required corresponding-source availability. See THIRD_PARTY_NOTICES.md.

## Proton build workflow

A manual workflow is available at `.github/workflows/build-proton-redist.yml`. It checks out the exact pinned Proton commit and recursively pinned submodules, then invokes the upstream SDK-container build flow and `make redist`. It requires a user-managed Linux x86-64 GitHub Actions runner with a working Docker or Podman installation and sufficient free disk space. The workflow is intentionally not attached to ordinary Android CI because Proton's SDK build is resource-intensive.

The generated artifact is a review input, not yet an Android-ready runtime. Before bundling, the redist must be inspected for required files, license notices, dynamic dependencies, and compatibility with the selected x86-64 glibc rootfs. The build workflow has not been executed unless a successful manual run is recorded.

## Reproducible payload assembly

After building the pinned upstream Proton redistributable and preparing an x86-64 glibc rootfs that contains executable Python 3, run:

```bash
python3 scripts/package-proton-runtime.py \
  --proton /absolute/path/to/proton-11.0-3 \
  --rootfs /absolute/path/to/x86_64-rootfs \
  --version proton-11.0-3+glibc-22.04
```

The packager verifies ELF architecture before copying anything: Box64 must be AArch64; Python 3, the glibc loader, and libc must be x86-64. It stages Proton, rootfs, and Box64 together, preserves symlinks and executable modes, then invokes the manifest generator to hash every regular file. It refuses incomplete or mismatched inputs and replaces the existing payload only after manifest generation succeeds.

The rootfs must be a real x86-64 Linux userspace, not Android's Bionic libraries. This packaging step does not create an Android Vulkan bridge and does not establish that DXVK/VKD3D-Proton can render through a Mali driver. That remains a separate runtime acceptance requirement.
