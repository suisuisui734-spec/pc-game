# Graphics path: Android Vulkan through Box64

## Intended path

Windows Direct3D 9/10/11 games use DXVK; Direct3D 12 games use VKD3D-Proton. Both ultimately require a working Vulkan implementation. The intended Android path is:

`x86-64 game → Proton/Wine → x86-64 DXVK or VKD3D-Proton → Box64 Vulkan wrapper → Android libvulkan.so → vendor Mali Vulkan driver`

Do not bundle Mesa Turnip for Mali devices as a substitute for the vendor driver. Turnip is a Mesa driver for Qualcomm Adreno GPUs; this project targets MediaTek/Mali.

## Box64 wrapper evidence

The pinned Box64 `v0.3.0` source contains `src/wrapped/wrappedvulkan.c` and generated Vulkan wrapper definitions. Its `src/library_list.h` maps both `libvulkan.so.1` and `libvulkan.so` to the Vulkan wrapper. This establishes that Box64 has an x86-64-to-host Vulkan wrapper implementation in that source revision; it does not prove that the wrapper successfully loads Android's system Vulkan loader or that every Vulkan structure/extension used by DXVK/VKD3D works on a specific Mali driver.

Upstream source:
- https://github.com/ptitSeb/box64/blob/v0.3.0/src/wrapped/wrappedvulkan.c
- https://github.com/ptitSeb/box64/blob/v0.3.0/src/library_list.h

## Current native diagnostic

The Android app now calls the system Vulkan loader, creates a Vulkan 1.0 instance, enumerates physical devices, and displays their device names, vendor/device IDs, and API version. This is a host-side check only. It does not run Box64, load the x86-64 Vulkan wrapper, create an x86-64 Vulkan instance, or test DXVK/VKD3D.

## Acceptance gate before claiming game graphics support

1. On the target MediaTek/Mali phone, the host diagnostic must enumerate the actual Mali GPU.
2. Run an x86-64 Vulkan probe under the bundled Box64 runtime and verify that Box64 resolves Android's system Vulkan loader rather than an incompatible x86-64 ICD from the rootfs.
3. Enumerate the same physical GPU from the x86-64 process.
4. Create a surface and swapchain using Android's supported native window integration; verify presentation and resize/lifecycle behavior.
5. Run a small DXVK D3D11 test, then a VKD3D-Proton D3D12 test. Record device, driver, extensions, logs, and frame output.
6. Repeat after app pause/resume and thermal steady state.

A successful Android Vulkan host probe alone must never be reported as Proton graphics compatibility.
