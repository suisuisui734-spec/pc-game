#include "cpu/x86_interpreter.h"

#include <array>
#include <cassert>
#include <cstdint>
#include <limits>

using pcgame::cpu::Mode;
using pcgame::cpu::State;
using pcgame::cpu::StopReason;
using pcgame::cpu::execute;

int main() {
    {
        constexpr std::array<std::uint8_t, 6> code{0xB8, 0x2A, 0, 0, 0, 0xF4};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[0] == 42);
        assert(state.rip == code.size());
    }
    {
        constexpr std::array<std::uint8_t, 11> code{
            0x48, 0xB8, 5, 0, 0, 0, 0, 0, 0, 0, // MOV RAX,5
            0xC3
        };
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::Returned);
        assert(state.gpr[0] == 5);
    }
    {
        constexpr std::array<std::uint8_t, 12> code{
            0x48, 0xB8, 0xFF, 0xFF, 0xFF, 0xFF, 0, 0, 0, 0,
            0x48, 0x05
        };
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
        assert(state.gpr[0] == 0xFFFFFFFFULL);
    }
    {
        constexpr std::array<std::uint8_t, 7> code{0xB8, 0xFF, 0xFF, 0xFF, 0xFF, 0x05, 1};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
    }
    {
        constexpr std::array<std::uint8_t, 7> code{
            0xB8, 0xFF, 0xFF, 0xFF, 0xFF, // MOV EAX,-1
            0x05, 0x01
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
    }
    {
        constexpr std::array<std::uint8_t, 10> code{
            0xB8, 1, 0, 0, 0,       // MOV EAX,1
            0x2D, 1, 0, 0, 0        // SUB EAX,1
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Returned);
        assert(state.gpr[0] == 0);
        assert((state.rflags & pcgame::cpu::flag::Zero) != 0);
    }
    {
        constexpr std::array<std::uint8_t, 12> code{
            0x48, 0xB8, 0x34, 0x12, 0, 0, 0, 0, 0, 0,
            0x48, 0x89
        };
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
    }
    {
        constexpr std::array<std::uint8_t, 2> code{0x89, 0x08}; // memory addressing unsupported
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::UnsupportedAddressing);
    }
    {
        constexpr std::array<std::uint8_t, 1> code{0x0F};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::UnsupportedOpcode);
    }
    {
        constexpr std::array<std::uint8_t, 1> code{0x90};
        State state{};
        const auto result = execute(Mode::X86_32, code, state, 1);
        assert(result.reason == StopReason::StepLimit);
    }
    {
        constexpr std::array<std::uint8_t, 1> code{0x90};
        State state{};
        const auto result = execute(Mode::X86_32, code, state, 0);
        assert(result.reason == StopReason::StepLimit);
        assert(result.instructions == 0);
    }
    return 0;
}
