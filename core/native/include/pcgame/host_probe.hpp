#pragma once

#include <string>

namespace pcgame::host {
std::string abi();
bool has_vulkan_loader() noexcept;
std::string vulkan_device_summary() noexcept;
}
