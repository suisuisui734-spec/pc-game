# Graphics subsystem

Start with the Android system Vulkan loader and vendor driver, including Mali. Detect Vulkan instance/device extensions and queue capabilities at runtime; never infer support from GPU branding alone.

DXVK and VKD3D-Proton are optional translation layers and must be selected only when the host Vulkan feature set meets their requirements. Loader presence does not prove device support or rendering correctness.
