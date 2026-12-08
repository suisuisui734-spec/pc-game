#include "pcgame/host_probe.hpp"

#include <dlfcn.h>
#include <sstream>
#include <vector>
#include <vulkan/vulkan.h>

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
namespace {
template <typename Function>
Function load_symbol(void* library, const char* name) noexcept {
    return reinterpret_cast<Function>(dlsym(library, name));
}

const char* result_name(VkResult result) noexcept {
    switch (result) {
        case VK_SUCCESS: return "VK_SUCCESS";
        case VK_INCOMPLETE: return "VK_INCOMPLETE";
        case VK_ERROR_INCOMPATIBLE_DRIVER: return "VK_ERROR_INCOMPATIBLE_DRIVER";
        case VK_ERROR_INITIALIZATION_FAILED: return "VK_ERROR_INITIALIZATION_FAILED";
        default: return "VkResult";
    }
}
}

std::string abi() { return PCGAME_HOST_ABI; }

bool has_vulkan_loader() noexcept {
    void* handle = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) return false;
    dlclose(handle);
    return true;
}

std::string vulkan_device_summary() noexcept {
    void* library = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (library == nullptr) return "Vulkan loader tidak dapat dimuat";

    const auto create_instance = load_symbol<PFN_vkCreateInstance>(library, "vkCreateInstance");
    const auto destroy_instance = load_symbol<PFN_vkDestroyInstance>(library, "vkDestroyInstance");
    const auto enumerate_devices = load_symbol<PFN_vkEnumeratePhysicalDevices>(library, "vkEnumeratePhysicalDevices");
    const auto get_properties = load_symbol<PFN_vkGetPhysicalDeviceProperties>(library, "vkGetPhysicalDeviceProperties");

    if (create_instance == nullptr || destroy_instance == nullptr ||
        enumerate_devices == nullptr || get_properties == nullptr) {
        dlclose(library);
        return "Vulkan loader ditemukan, tetapi entry point wajib tidak tersedia";
    }

    VkApplicationInfo app_info{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    app_info.pApplicationName = "PC Game host probe";
    app_info.applicationVersion = 1;
    app_info.pEngineName = "PC Game";
    app_info.engineVersion = 1;
    app_info.apiVersion = VK_API_VERSION_1_0;

    VkInstanceCreateInfo create_info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    create_info.pApplicationInfo = &app_info;

    VkInstance instance = VK_NULL_HANDLE;
    const VkResult create_result = create_instance(&create_info, nullptr, &instance);
    if (create_result != VK_SUCCESS) {
        dlclose(library);
        return std::string("vkCreateInstance gagal: ") + result_name(create_result);
    }

    std::uint32_t count = 0;
    VkResult result = enumerate_devices(instance, &count, nullptr);
    if (result != VK_SUCCESS || count == 0) {
        destroy_instance(instance, nullptr);
        dlclose(library);
        return result == VK_SUCCESS
            ? "Vulkan aktif, tetapi tidak ada physical device"
            : std::string("Enumerasi GPU gagal: ") + result_name(result);
    }

    std::vector<VkPhysicalDevice> devices(count);
    result = enumerate_devices(instance, &count, devices.data());
    if (result != VK_SUCCESS && result != VK_INCOMPLETE) {
        destroy_instance(instance, nullptr);
        dlclose(library);
        return std::string("Pembacaan daftar GPU gagal: ") + result_name(result);
    }

    std::ostringstream output;
    output << "Vulkan host aktif • " << count << " GPU";
    const std::uint32_t safe_count = count < devices.size() ? count : static_cast<std::uint32_t>(devices.size());
    for (std::uint32_t index = 0; index < safe_count; ++index) {
        VkPhysicalDeviceProperties properties{};
        get_properties(devices[index], &properties);
        output << "\n" << properties.deviceName
               << " (vendor 0x" << std::hex << properties.vendorID
               << ", device 0x" << properties.deviceID << std::dec
               << ", API " << VK_VERSION_MAJOR(properties.apiVersion) << "."
               << VK_VERSION_MINOR(properties.apiVersion) << "."
               << VK_VERSION_PATCH(properties.apiVersion) << ")";
    }

    destroy_instance(instance, nullptr);
    dlclose(library);
    return output.str();
}
}
