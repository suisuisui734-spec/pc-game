#include "guest_memory.h"

#include <algorithm>
#include <limits>
#include <iterator>
#include <new>
#include <stdexcept>
#include <utility>

namespace pcgame::memory {
namespace {

constexpr std::uint8_t kKnownPermissionBits =
    static_cast<std::uint8_t>(Permission::Read) |
    static_cast<std::uint8_t>(Permission::Write) |
    static_cast<std::uint8_t>(Permission::Execute);

bool valid_range(std::uint64_t base, std::size_t size,
                 std::uint64_t& end) noexcept {
    if (size == 0U) return false;
    const auto length = static_cast<std::uint64_t>(size);
    if (length > std::numeric_limits<std::uint64_t>::max() - base) return false;
    end = base + length;
    return true;
}

} // namespace

bool GuestMemory::map(std::uint64_t base, std::size_t size,
                      Permission permissions) {
    std::uint64_t end = 0;
    const auto permission_bits = static_cast<std::uint8_t>(permissions);
    if (!valid_range(base, size, end) || permission_bits == 0U ||
        (permission_bits & static_cast<std::uint8_t>(~kKnownPermissionBits)) != 0U)
        return false;

    const auto position = std::lower_bound(
        regions_.begin(), regions_.end(), base,
        [](const Region& region, std::uint64_t value) {
            return region.base < value;
        });

    if (position != regions_.end() && position->base < end) return false;
    if (position != regions_.begin() && std::prev(position)->end > base)
        return false;

    try {
        Region region{base, end, permissions, std::vector<std::uint8_t>(size, 0)};
        regions_.insert(position, std::move(region));
    } catch (const std::bad_alloc&) {
        return false;
    } catch (const std::length_error&) {
        return false;
    }
    return true;
}

bool GuestMemory::unmap(std::uint64_t base) noexcept {
    const auto position = std::lower_bound(
        regions_.begin(), regions_.end(), base,
        [](const Region& region, std::uint64_t value) {
            return region.base < value;
        });
    if (position == regions_.end() || position->base != base) return false;
    regions_.erase(position);
    return true;
}

std::size_t GuestMemory::find_region(std::uint64_t address) const noexcept {
    const auto position = std::upper_bound(
        regions_.begin(), regions_.end(), address,
        [](std::uint64_t value, const Region& region) {
            return value < region.base;
        });
    if (position == regions_.begin()) return regions_.size();
    const auto candidate = std::prev(position);
    return address < candidate->end
        ? static_cast<std::size_t>(candidate - regions_.begin())
        : regions_.size();
}

bool GuestMemory::check(std::uint64_t address, std::size_t size,
                        Permission permission) const noexcept {
    std::uint64_t end = 0;
    if (!valid_range(address, size, end) || permission == Permission::None)
        return false;
    const std::size_t index = find_region(address);
    if (index == regions_.size()) return false;
    const Region& region = regions_[index];
    return end <= region.end && has_permission(region.permissions, permission);
}

bool GuestMemory::read(std::uint64_t address,
                       std::span<std::uint8_t> output) const noexcept {
    if (!check(address, output.size(), Permission::Read)) return false;
    const Region& region = regions_[find_region(address)];
    const auto offset = static_cast<std::size_t>(address - region.base);
    std::copy_n(region.bytes.data() + offset, output.size(), output.data());
    return true;
}

bool GuestMemory::write(std::uint64_t address,
                        std::span<const std::uint8_t> input) noexcept {
    if (!check(address, input.size(), Permission::Write)) return false;
    Region& region = regions_[find_region(address)];
    const auto offset = static_cast<std::size_t>(address - region.base);
    std::copy_n(input.data(), input.size(), region.bytes.data() + offset);
    return true;
}

} // namespace pcgame::memory
