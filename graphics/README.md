# Graphics subsystem

## Initial required path

Use the Android system Vulkan loader and the device vendor driver. On MediaTek/Mali devices, this means the installed Mali Vulkan implementation; do not package a replacement GPU driver in the APK or runtime.

Probe Vulkan instance/device extensions, API version, queue families, and required features at runtime. A Vulkan loader or device name alone does not prove that a game graphics path is supported.

## Optional components (not part of the minimal install)

- DXVK: optional Direct3D 9/10/11-to-Vulkan translation.
- VKD3D-Proton: optional Direct3D 12-to-Vulkan translation.
- D8VK: optional legacy Direct3D 8 translation.

These must be separate, versioned packages and selected only when a game's API needs them and the host Vulkan capabilities satisfy their requirements. Do not download or install them by default.

## Fallback

WineD3D may be evaluated as a per-game fallback where supported, but it is not a guarantee of acceptable performance on every Mali device.

## Current implementation status

The current native core does not yet implement a complete Vulkan capability probe or a working rendering backend. UI must show the backend as unverified/unavailable until a real probe and rendering test pass.
