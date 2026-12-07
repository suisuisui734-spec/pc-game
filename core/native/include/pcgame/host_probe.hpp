#pragma once
#include <string>

namespace pcgame::host {
std::string abi();
bool has_vulkan_loader() noexcept;
}
