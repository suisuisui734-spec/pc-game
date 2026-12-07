# PC Game Android UI


## Truthful status presentation

- Library is an empty state until import and game-launch services exist.
- Containers reports that prefix management is not implemented.
- Vulkan loader detection is only a host signal; it does not claim Vulkan rendering compatibility.
- Performance metrics are intentionally omitted until measured native telemetry exists.

## Visual system

Dark navy surfaces, cyan primary accent, lime status accent, high-contrast typography, and Android Material 3 navigation. Launcher icon uses a scalable adaptive vector drawable so it does not add a large raster asset to the APK.

The Runtime management tab is intentionally absent. Runtime initialization is intended to be internal; until real Box64/Wine/rootfs payloads and bootstrap are integrated, the Library status reports that the bundled payload is unavailable.
