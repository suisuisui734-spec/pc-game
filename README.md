# PC Game

Android PC-game compatibility project for ARM64 MediaTek devices.

## New modular layout
- app/: Android application (Kotlin + Jetpack Compose)
- core/native/: JNI boundary and host capability probes (C++20)
- core/box64/: pinned Box64 integration boundary
- runtime/: external Wine/Proton runtime management
- container/: per-game prefix and launch configuration
- graphics/: Android Vulkan capability and backend boundary
- docs/: architecture and licensing

## Status
This branch creates the new application foundation. It does not yet include a working Windows compatibility stack. Box64 execution, Wine/Proton payloads, DXVK/VKD3D, game launching, and Vulkan presentation still require implementation and device validation.

CPU translation target: Box64 on ARM64. GPU target: Android system Vulkan driver, including Mali. Turnip is not bundled or assumed for Mali.

## Build
Use JDK 17, Android SDK 35, Android NDK, and CMake 3.22.1. Run :app:assembleDebug from Android Studio or Gradle.

Large runtime payloads are kept outside the APK. Runtime installation must verify SHA-256 and reject unsafe archive paths.

See LICENSE and THIRD_PARTY_NOTICES.md. GameNative source is GPL-3.0; any adapted code must comply with that license. No proprietary GameNative binaries or assets are copied.
