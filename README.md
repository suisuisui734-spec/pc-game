# PC Game

MediaTek-focused Android PC gaming environment. Native bring-up project.

## Current status

- Kotlin Android launcher shell.
- ARM64 Android native library (C++20/JNI).
- Custom x86/x86-64 interpreter prototype with 16 GPR slots.
- Initial instruction semantics: NOP, HLT, RET-stop, MOV immediate, register MOV, register XOR, accumulator ADD/SUB/CMP, short JZ/JNZ.
- Arithmetic status flags: CF, PF, ZF, SF, OF.
- Explicit unsupported-opcode and unsupported-memory-addressing results.
- Native host tests and GitHub Actions Android debug workflow.

## Important limitations

This is **not yet a Windows PC emulator** and cannot launch Windows games. The interpreter is a bring-up prototype, not a complete x86 decoder. It does not yet implement guest memory, stack semantics, interrupts/exceptions, floating point/SIMD, system instructions, calling conventions, or ARM64 dynamic recompilation. The RET opcode currently stops execution rather than popping a guest return address. Memory-form ModRM instructions are rejected.

Wine, DXVK, and a game-capable bundled runtime are not integrated yet. Bundling a Windows runtime will require dependency, ABI, licensing, and APK-size audits.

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

## Next engineering milestones

1. Expand decoder coverage and build table-driven decode tests.
2. Add a guest memory model, stack, and exception model.
3. Add differential tests against a trusted x86 reference.
4. Design an ARM64 dynamic recompiler only after interpreter correctness.
5. Integrate Wine and graphics stack with license audits.
6. Add verified bundled runtime payload and package-size checks.

Third-party components must retain their original licenses and notices.
