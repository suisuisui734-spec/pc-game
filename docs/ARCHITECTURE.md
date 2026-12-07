# Architecture

Target flow:
Android UI -> Container service -> Runtime service -> Wine/Proton -> Box64 for x86-64 code -> DXVK/VKD3D where supported -> Android Vulkan driver -> display surface.

Boundaries:
- UI does not own native process handles.
- Container metadata is separate from runtime payload files.
- Runtime installation is transactional and content-verified.
- Native code exposes narrow JNI methods; long-running work must not run on the UI thread.
- GPU capability is discovered from Vulkan rather than guessed from SoC names.

Complexity and risk:
- Keyed container lookup: expected O(1); serialization: O(n).
- Runtime digest verification: O(total bytes); extraction: O(files + bytes).
- Critical cases: interrupted downloads, corrupt archives, path traversal, concurrent prefix access, and process cleanup after Activity recreation.
- Large runtime payloads stay outside the APK.
