# PC Game Android UI

## Truthful status presentation

- Library is an empty state until import and game-launch services exist.
- Containers reports that per-game Proton prefix management is not implemented.
- Vulkan loader detection is only a host signal; it does not claim Vulkan rendering compatibility.
- Performance metrics are intentionally omitted until measured native telemetry exists.
- No Runtime tab is exposed; runtime management is internal.

## Visual system

Dark navy surfaces, cyan primary accent, lime status accent, high-contrast typography, and Android Material 3 navigation. Launcher icon uses a scalable adaptive vector drawable so it does not add a large raster asset to the APK.

The target compatibility stack is Proton x86-64 executed through Box64 ARM64 with matching glibc userspace. Until the actual payload, bootstrap, and launcher are validated, Library must report the bundled runtime as unavailable.
