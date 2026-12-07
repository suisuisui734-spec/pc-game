#include "cpu/x86_interpreter.h"
#include <array>
#include <cassert>
#include <cstdint>

int main() {
    using namespace pcgame::cpu;
    {
        constexpr std::array<std::uint8_t, 6> code{0xB8, 0x2A, 0, 0, 0, 0xF4};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.rax == 42);
    }
    {
        constexpr std::array<std::uint8_t, 12> code{0x48, 0xB8, 5, 0, 0, 0, 0, 0, 0, 0, 0x48, 0x05};
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
        assert(state.rax == 5);
    }
    {
        constexpr std::array<std::uint8_t, 1> code{0x0F};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::UnsupportedOpcode);
    }
    return 0;
}
