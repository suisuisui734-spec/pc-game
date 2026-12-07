# PC Game

Android PC-game compatibility project for ARM64 MediaTek devices.

## Project layout
- app/: Android application (Kotlin + Jetpack Compose)
- core/native/: JNI boundary and host capability probes (C++20)
- core/box64/: Box64 integration boundary
- runtime/: bundled Proton/Box64 runtime profile and bootstrap contract
- container/: per-game Proton prefix and launch configuration
- graphics/: Android Vulkan capability and backend boundary
- docs/: architecture and licensing

## Target execution stack
Box64 on Android ARM64 -> Proton x86-64 (including its Wine and bundled graphics components) -> Android system Vulkan/vendor driver. The x86-64 glibc userspace must match the Proton build. No standalone Wine selector, ARM64EC, FEX, or Turnip-on-Mali path is planned.

## Current status
This is still an application foundation, not a working Windows-game emulator. Proton payload, matching glibc rootfs, verified runtime bootstrap, prefix management, process launcher, and real Mali Vulkan rendering are not yet integrated or device-tested. The latest successful prior CI run produced an APK but did not run the Box64 build step because the workflow change landed afterward.

## Build
Use JDK 17, Android SDK 35, Android NDK, and CMake 3.22.1. Run :app:assembleDebug from Android Studio or Gradle.

The final APK is intended to bundle a versioned Proton/Box64 payload. Its size must be measured before accepting the bundled distribution.

See LICENSE and THIRD_PARTY_NOTICES.md. Preserve all upstream component licenses and redistribution obligations.
