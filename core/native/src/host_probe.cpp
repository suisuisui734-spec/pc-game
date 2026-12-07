#include "pcgame/host_probe.hpp"
#include <dlfcn.h>

#if defined(__aarch64__)
#define PCGAME_HOST_ABI "arm64-v8a"
#elif defined(__arm__)
#define PCGAME_HOST_ABI "armeabi-v7a"
#elif defined(__x86_64__)
#define PCGAME_HOST_ABI "x86_64"
#elif defined(__i386__)
#define PCGAME_HOST_ABI "x86"
#else
#define PCGAME_HOST_ABI "unknown"
#endif

namespace pcgame::host {
std::string abi() { return PCGAME_HOST_ABI; }

bool has_vulkan_loader() noexcept {
    void* handle = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) return false;
    dlclose(handle);
    return true;
}
}
