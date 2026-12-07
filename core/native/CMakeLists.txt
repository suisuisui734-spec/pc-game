cmake_minimum_required(VERSION 3.22.1)
project(pcgame_core LANGUAGES CXX)

add_library(pcgame_core SHARED
    src/jni_bridge.cpp
    src/host_probe.cpp
)
target_compile_features(pcgame_core PRIVATE cxx_std_20)
target_compile_options(pcgame_core PRIVATE -Wall -Wextra -Wpedantic)
target_link_libraries(pcgame_core PRIVATE android log dl)
