# PC Game Android UI

The Compose UI provides four navigable sections: Library, Containers, Runtime, and Settings.

## Truthful status presentation

- Library is an empty state until import and game-launch services exist.
- Containers reports that prefix management is not implemented.
- Runtime lists the minimal Box64 + Wine + matching glibc rootfs profile, but never marks packages installed without a verified installer result.
- Vulkan loader detection is only a host signal; it does not claim Vulkan rendering compatibility.
- Performance metrics are intentionally omitted until measured native telemetry exists.

## Visual system

Dark navy surfaces, cyan primary accent, lime status accent, high-contrast typography, and Android Material 3 navigation. Launcher icon uses a scalable adaptive vector drawable so it does not add a large raster asset to the APK.
