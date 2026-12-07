# Bundled Proton runtime target

PC Game targets one internal compatibility stack: Proton x86-64 + Box64 ARM64. There is no Runtime tab and no standalone Wine selector.

## Required payload

| Component | Architecture | Purpose |
|---|---|---|
| Box64 | Android arm64-v8a | Translate x86-64 Linux userspace execution to ARM64 |
| Proton redistributable | Linux x86-64 | Windows compatibility, Proton Wine build and bundled components |
| glibc userspace/rootfs | Linux x86-64 | Dynamic loader and libraries required by the pinned Proton build |
| Runtime manifest | Architecture-neutral | Versions, file inventory, SHA-256 digests, licenses |

Proton's bundled graphics components, including DXVK and VKD3D-Proton where present, must remain version-matched to that Proton build. Do not overlay unrelated standalone copies.

## Packaging and bootstrap requirements

The final APK target bundles the runtime archive in assets. On first launch, an internal bootstrap verifies the manifest and digests, safely extracts into app-private staging storage, verifies extracted files, and atomically activates the runtime. Reject path traversal, unsafe links, and device nodes. Extraction runs off the UI thread and uses a single-flight lock. Failed extraction must leave the previous valid runtime intact.

The installed runtime consumes additional private storage. APK compressed size and installed size must both be measured; a complete Proton distribution may make the APK substantially larger than the current UI-only APK.

## Current status (not yet integrated)

No Proton redistributable, matching glibc rootfs, signed/versioned manifest, or runtime bootstrap is present. Box64 has a reproducible build script, but the prior successful CI run did not execute that step because the workflow update landed after the run. The current APK therefore does not contain a verified Box64 payload either. Do not mark runtime ready or launch games until all components pass integration tests.

## Compatibility scope

Initial target is x86-64 Windows games. 32-bit Windows games require a separately validated WoW64/32-bit dependency path and are not implied by this profile. Android system Vulkan and the Mali vendor driver are used; Turnip is not bundled or assumed.

## Licensing

Proton and each bundled subcomponent have individual license and redistribution obligations. Preserve upstream notices, source references, and required corresponding-source availability. See THIRD_PARTY_NOTICES.md.
