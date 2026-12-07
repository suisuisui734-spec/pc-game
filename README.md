# PC Game

**PC Game** is an Android ARM64 PC-game compatibility environment, initially focused on MediaTek devices with Mali GPUs.

## Current architecture

- Android application shell (Kotlin).
- Native Android host layer (C++20/JNI).
- **Box64 is the primary x86-64 Linux execution engine**. The project pins the Nex64 Box64 source revision `2efc5e2daf62a74f8c26eaefc46fc03f4e65b5d9` and builds it for Android ARM64 with the ARM64 dynamic recompiler.
- Guest-memory utilities are retained as a separately tested host-side subsystem.
- The previous custom x86 interpreter remains only as an isolated research/test prototype; it is not linked into the application runtime.

## Important compatibility boundaries

Box64 executes **x86-64 Linux ELF programs** on ARM64. Box64 alone is not a Windows emulator and does not make Windows games launchable.

A Windows game runtime still requires a compatible Wine/Proton environment, the required x86-64 Linux libraries, and a graphics translation stack that works with the device's Android driver. 32-bit x86 support is not included in this ARM64-only build. No ARM64EC path is enabled.

Mali support is a separate graphics integration milestone. Qualcomm Turnip is an Adreno driver and must not be treated as a Mali driver. This repository does not yet claim DXVK, VKD3D-Proton, Wine, or a game-ready Mali Vulkan/OpenGL stack is integrated.

## Build requirements

- JDK 17
- Android SDK platform 35 and build tools 35.0.0
- Android NDK 27.2.12479018
- CMake 3.22.1
- Gradle 8.9
- Network access during the first native build to fetch the pinned Box64 source revision

Build the ARM64 debug APK:

```bash
gradle --no-daemon assembleDebug
```

The APK packages the Box64 executable in the ARM64 native-library directory under the filename `libbox64.so`. It is an executable, not a JNI shared library; do not pass it to `System.loadLibrary`. Runtime process launch and Wine integration remain separate validated milestones.

## Continuous integration

Build workflow uses the runner-provided Android command-line tools and installs only the SDK packages required for this ARM64 target.

Every push to `main` and every pull request runs native core tests and an Android ARM64 debug APK build. The Android job verifies that the packaged Box64 executable is an ELF64 AArch64 binary and that it is present in the APK. Download the `pc-game-debug-apk` artifact from the successful workflow run.

## Native tests

```bash
g++ -std=c++20 -Wall -Wextra -Werror -Iapp/src/main/cpp \
  app/src/main/cpp/cpu/x86_interpreter.cpp \
  app/src/main/cpp/memory/guest_memory.cpp \
  tests/core_test.cpp -o cpu_core_test
./cpu_core_test

g++ -std=c++20 -Wall -Wextra -Werror -Iapp/src/main/cpp \
  app/src/main/cpp/memory/guest_memory.cpp \
  tests/memory_test.cpp -o memory_test
./memory_test
```

## Roadmap

1. Verify the Box64 executable on-device and validate its Bionic/Android syscall behavior.
2. Add a controlled Linux root filesystem and x86-64 library payload.
3. Integrate Wine/Proton only after Box64 runtime validation.
4. Implement a Mali-specific graphics path and test Vulkan/OpenGL capabilities on real MediaTek hardware.
5. Add per-game profiles, frame pacing, memory limits, and thermal-aware scheduling.
6. Add 32-bit compatibility only after selecting and validating a separate compatible execution path.

## Third-party source

Box64 is distributed under the MIT License. Its original copyright and license are retained in the Nex64 source repository. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Do not describe this project as a finished Windows PC emulator until the Wine, graphics, and game-launch path has passed device testing.
