cmake_minimum_required(VERSION 3.22.1)
project(pcgame_core LANGUAGES C CXX ASM)

include(ExternalProject)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(pcgame_core SHARED
    jni_bridge.cpp
    memory/guest_memory.cpp
)
target_include_directories(pcgame_core PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_features(pcgame_core PRIVATE cxx_std_20)
target_compile_options(pcgame_core PRIVATE
    -Wall -Wextra -Werror
    -fvisibility=hidden
)

if(ANDROID)
    if(NOT ANDROID_ABI STREQUAL "arm64-v8a")
        message(FATAL_ERROR "PC Game currently supports Android arm64-v8a only; received ${ANDROID_ABI}")
    endif()

    # Pin the Box64 source to an immutable commit so CI and local builds are reproducible.
    set(BOX64_GIT_REPOSITORY "https://github.com/suisuisui734-spec/nex64.git")
    set(BOX64_GIT_COMMIT "2efc5e2daf62a74f8c26eaefc46fc03f4e65b5d9")
    set(BOX64_BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/box64-build")
    if(DEFINED PCGAME_BOX64_PACKAGE_DIR AND NOT PCGAME_BOX64_PACKAGE_DIR STREQUAL "")
        set(BOX64_PACKAGE_DIR "${PCGAME_BOX64_PACKAGE_DIR}")
    else()
        set(BOX64_PACKAGE_DIR "${CMAKE_CURRENT_BINARY_DIR}/generated-box64/arm64-v8a")
    endif()
    set(BOX64_PACKAGE_FILE "${BOX64_PACKAGE_DIR}/libbox64.so")

    set(BOX64_CMAKE_ARGS
        -DCMAKE_BUILD_TYPE=Release
        -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}
        -DANDROID=ON
        -DARM64=ON
        -DARM_DYNAREC=ON
        -DBOX32=OFF
        -DBOX32_BINFMT=OFF
        -DNOLOADADDR=ON
        -DNO_LIB_INSTALL=ON
        -DNO_CONF_INSTALL=ON
        -DBUNDLE_X86_LIBS=OFF
        -DGDBJIT=OFF
        -DWOW64=OFF
        -DARM64EC=OFF
        -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=android-26
        -DCMAKE_ANDROID_NDK=${CMAKE_ANDROID_NDK}
        -DCMAKE_ANDROID_STL_TYPE=c++_shared
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON
    )

    ExternalProject_Add(box64_external
        GIT_REPOSITORY "${BOX64_GIT_REPOSITORY}"
        GIT_TAG "${BOX64_GIT_COMMIT}"
        GIT_SHALLOW FALSE
        UPDATE_COMMAND ""
        SOURCE_DIR "${CMAKE_CURRENT_BINARY_DIR}/box64-src"
        BINARY_DIR "${BOX64_BINARY_DIR}"
        CMAKE_ARGS ${BOX64_CMAKE_ARGS}
        BUILD_COMMAND ${CMAKE_COMMAND} --build <BINARY_DIR> --target box64 --config Release
        INSTALL_COMMAND ""
        BUILD_BYPRODUCTS "${BOX64_BINARY_DIR}/box64"
        USES_TERMINAL_DOWNLOAD TRUE
        USES_TERMINAL_CONFIGURE TRUE
        USES_TERMINAL_BUILD TRUE
    )

    add_custom_command(
        OUTPUT "${BOX64_PACKAGE_FILE}"
        COMMAND ${CMAKE_COMMAND} -E make_directory "${BOX64_PACKAGE_DIR}"
        COMMAND ${CMAKE_COMMAND} -E copy_if_different
            "${BOX64_BINARY_DIR}/box64"
            "${BOX64_PACKAGE_FILE}"
        COMMAND ${CMAKE_COMMAND} -E chmod +x "${BOX64_PACKAGE_FILE}"
        DEPENDS box64_external
        COMMENT "Packaging the ARM64 Box64 executable for the Android app"
        VERBATIM
    )
    add_custom_target(box64_android_package ALL DEPENDS "${BOX64_PACKAGE_FILE}")
    add_dependencies(pcgame_core box64_android_package)

    message(STATUS "PC Game: Box64 ARM64 Dynarec enabled; source revision 2efc5e2daf62a74f8c26eaefc46fc03f4e65b5d9")
else()
    message(STATUS "PC Game: Box64 Android runtime is only built with the Android NDK toolchain")
endif()
