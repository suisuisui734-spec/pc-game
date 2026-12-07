# PC Game

MediaTek-focused Android PC gaming environment. Initial native foundation.

## Current status
- Kotlin Android launcher shell
- ARM64 Android native library (C++20/JNI)
- Small custom x86/x86-64 interpreter prototype
- Host-side native tests
- GitHub Actions workflow for native tests and Android debug APK

## Important limitations
This is **not yet a Windows PC emulator** and cannot launch Windows games. The CPU core currently implements only a tiny instruction subset (NOP, accumulator MOV/ADD immediate, RET, HLT). There is no complete x86 decoder, ARM64 dynamic recompiler, Wine, DXVK, or bundled Windows runtime yet.

## Build
Requires JDK 17, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1, and Gradle 8.9.

```bash
gradle assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Native tests
```bash
g++ -std=c++20 -Wall -Wextra -Werror -Iapp/src/main/cpp app/src/main/cpp/cpu/x86_interpreter.cpp tests/core_test.cpp -o cpu_core_test
./cpu_core_test
```

## Roadmap
1. Expand x86 and x86-64 decoder and architectural state.
2. Add complete instruction semantics and differential tests.
3. Add guest memory mapping and exception model.
4. Design ARM64 dynamic recompiler after interpreter correctness.
5. Integrate Wine and graphics stack with license audits.
6. Add verified bundled runtime payload and package-size checks.

Third-party components must retain their original licenses and notices.
