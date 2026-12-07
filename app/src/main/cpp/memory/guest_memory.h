#pragma once

#include <cstddef>
#include <cstdint>
#include <span>
#include <vector>

namespace pcgame::memory {

enum class Permission : std::uint8_t {
    None = 0,
    Read = 1U << 0U,
    Write = 1U << 1U,
    Execute = 1U << 2U
};

constexpr Permission operator|(Permission lhs, Permission rhs) noexcept {
    return static_cast<Permission>(static_cast<std::uint8_t>(lhs) |
                                  static_cast<std::uint8_t>(rhs));
}

constexpr bool has_permission(Permission value, Permission requested) noexcept {
    return (static_cast<std::uint8_t>(value) &
            static_cast<std::uint8_t>(requested)) ==
           static_cast<std::uint8_t>(requested);
}

class GuestMemory final {
public:
    GuestMemory() = default;
    GuestMemory(const GuestMemory&) = delete;
    GuestMemory& operator=(const GuestMemory&) = delete;
    GuestMemory(GuestMemory&&) noexcept = default;
    GuestMemory& operator=(GuestMemory&&) noexcept = default;

    // Maps a zero-initialized guest region. Regions cannot overlap.
    [[nodiscard]] bool map(std::uint64_t base, std::size_t size,
                           Permission permissions);

    // Unmaps only a region whose base exactly matches the supplied address.
    [[nodiscard]] bool unmap(std::uint64_t base) noexcept;

    [[nodiscard]] bool read(std::uint64_t address,
                            std::span<std::uint8_t> output) const noexcept;
    [[nodiscard]] bool write(std::uint64_t address,
                             std::span<const std::uint8_t> input) noexcept;
    [[nodiscard]] bool check(std::uint64_t address, std::size_t size,
                             Permission permission) const noexcept;

    [[nodiscard]] std::size_t region_count() const noexcept {
        return regions_.size();
    }

private:
    struct Region {
        std::uint64_t base;
        std::uint64_t end;
        Permission permissions;
        std::vector<std::uint8_t> bytes;
    };

    [[nodiscard]] std::size_t find_region(std::uint64_t address) const noexcept;
    std::vector<Region> regions_;
};

} // namespace pcgame::memory
