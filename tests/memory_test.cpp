#include "memory/guest_memory.h"

#include <array>
#include <cassert>
#include <cstdint>
#include <limits>

using pcgame::memory::GuestMemory;
using pcgame::memory::Permission;

int main() {
    GuestMemory memory;
    constexpr std::uint64_t base = 0x1000;
    constexpr auto rw = Permission::Read | Permission::Write;

    assert(memory.map(base, 32, rw));
    assert(memory.region_count() == 1);

    constexpr std::array<std::uint8_t, 4> input{0xDE, 0xAD, 0xBE, 0xEF};
    assert(memory.write(base + 8, input));

    std::array<std::uint8_t, 4> output{};
    assert(memory.read(base + 8, output));
    assert(output == input);

    assert(!memory.map(base + 16, 8, rw)); // overlap
    assert(!memory.map(base - 1, 4, rw));  // overlap from below
    assert(!memory.map(0x2000, 0, rw));    // empty mapping
    assert(!memory.map(std::numeric_limits<std::uint64_t>::max() - 2, 8, rw));
    assert(!memory.map(0x3000, 4, Permission::None));

    assert(!memory.read(base + 30, output)); // crosses region boundary
    assert(!memory.write(base + 30, input));
    assert(!memory.read(base, std::span<std::uint8_t>{}));
    assert(!memory.check(base, 1, Permission::Execute));

    assert(memory.map(0x2000, 16, Permission::Read | Permission::Execute));
    assert(memory.check(0x2000, 16, Permission::Execute));
    assert(!memory.check(0x2000, 1, Permission::Write));
    assert(!memory.write(0x2000, input));

    assert(!memory.unmap(0x2001)); // exact base required
    assert(memory.unmap(base));
    assert(memory.region_count() == 1);
    assert(!memory.read(base, output));
    assert(memory.unmap(0x2000));
    assert(memory.region_count() == 0);

    return 0;
}
