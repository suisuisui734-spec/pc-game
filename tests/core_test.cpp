#include "cpu/x86_interpreter.h"

#include <array>
#include <cassert>
#include <cstdint>

using pcgame::cpu::Mode;
using pcgame::cpu::State;
using pcgame::cpu::StopReason;
using pcgame::cpu::execute;

int main() {
    // x86-32: MOV EAX,42; HLT.
    {
        constexpr std::array<std::uint8_t, 6> code{0xB8, 42, 0, 0, 0, 0xF4};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[0] == 42);
        assert(state.rip == code.size());
    }

    // x86-64: MOV RAX,5; RET-stop.
    {
        constexpr std::array<std::uint8_t, 11> code{
            0x48, 0xB8, 5, 0, 0, 0, 0, 0, 0, 0, 0xC3
        };
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::Returned);
        assert(state.gpr[0] == 5);
    }

    // REX.B selects R8 for MOV R8, imm64.
    {
        constexpr std::array<std::uint8_t, 11> code{
            0x49, 0xB8, 0x78, 0x56, 0x34, 0x12, 0, 0, 0, 0, 0xF4
        };
        State state{};
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[8] == 0x12345678ULL);
    }

    // Register MOV: MOV EBX,7; MOV EAX,EBX.
    {
        constexpr std::array<std::uint8_t, 11> code{
            0xBB, 7, 0, 0, 0, 0x89, 0xD8, 0xF4, 0, 0, 0
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[0] == 7);
        assert(state.gpr[3] == 7);
    }

    // XOR EAX,EAX sets ZF and PF and clears CF/OF.
    {
        constexpr std::array<std::uint8_t, 3> code{0x31, 0xC0, 0xF4};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[0] == 0);
        assert((state.rflags & pcgame::cpu::flag::Zero) != 0);
        assert((state.rflags & pcgame::cpu::flag::Parity) != 0);
        assert((state.rflags & pcgame::cpu::flag::Carry) == 0);
        assert((state.rflags & pcgame::cpu::flag::Overflow) == 0);
    }

    // SUB EAX,1 from zero wraps and sets borrow/carry.
    {
        constexpr std::array<std::uint8_t, 10> code{
            0xB8, 0, 0, 0, 0, 0x2D, 1, 0, 0, 0
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Returned);
        assert(state.gpr[0] == 0xFFFFFFFFULL);
        assert((state.rflags & pcgame::cpu::flag::Carry) != 0);
        assert((state.rflags & pcgame::cpu::flag::Sign) != 0);
    }

    // ADD EAX,1 at signed max sets signed overflow.
    {
        constexpr std::array<std::uint8_t, 10> code{
            0xB8, 0xFF, 0xFF, 0xFF, 0x7F, 0x05, 1, 0, 0, 0
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Returned);
        assert(state.gpr[0] == 0x80000000ULL);
        assert((state.rflags & pcgame::cpu::flag::Overflow) != 0);
        assert((state.rflags & pcgame::cpu::flag::Sign) != 0);
    }

    // CMP sets ZF; JZ skips the NOP and reaches HLT.
    {
        constexpr std::array<std::uint8_t, 14> code{
            0xB8, 0, 0, 0, 0, 0x3D, 0, 0, 0, 0,
            0x74, 0x01, 0x90, 0xF4
        };
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::Halted);
        assert((state.rflags & pcgame::cpu::flag::Zero) != 0);
    }

    // Truncated MOV immediate must fail without reading past the buffer.
    {
        constexpr std::array<std::uint8_t, 3> code{0xB8, 0x11, 0x22};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::TruncatedInstruction);
    }

    // Memory-form ModRM is intentionally rejected by this register-only core.
    {
        constexpr std::array<std::uint8_t, 2> code{0x89, 0x08};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::UnsupportedAddressing);
    }

    // Unknown instructions fail explicitly.
    {
        constexpr std::array<std::uint8_t, 1> code{0x0F};
        State state{};
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::UnsupportedOpcode);
    }

    // The execution budget is enforced, including a zero-sized budget.
    {
        constexpr std::array<std::uint8_t, 1> code{0x90};
        State state{};
        const auto result = execute(Mode::X86_32, code, state, 1);
        assert(result.reason == StopReason::StepLimit);
        const auto empty_budget = execute(Mode::X86_32, code, state, 0);
        assert(empty_budget.reason == StopReason::StepLimit);
        assert(empty_budget.instructions == 0);
    }


    // A 32-bit destination write zero-extends into the 64-bit register.
    {
        constexpr std::array<std::uint8_t, 6> code{0xB8, 0xEF, 0xCD, 0xAB, 0x89, 0xF4};
        State state{};
        state.gpr[0] = 0xFFFF000000000000ULL;
        const auto result = execute(Mode::X86_64, code, state);
        assert(result.reason == StopReason::Halted);
        assert(state.gpr[0] == 0x89ABCDEFULL);
    }

    // A short conditional branch outside the supplied code buffer is rejected.
    {
        constexpr std::array<std::uint8_t, 2> code{0x74, 0x7F};
        State state{};
        state.rflags |= pcgame::cpu::flag::Zero;
        const auto result = execute(Mode::X86_32, code, state);
        assert(result.reason == StopReason::InvalidInstruction);
    }

    // A guest loop cannot exceed the configured instruction budget.
    {
        constexpr std::array<std::uint8_t, 2> code{0x75, 0xFE}; // JNZ to self
        State state{};
        const auto result = execute(Mode::X86_32, code, state, 3);
        assert(result.reason == StopReason::StepLimit);
        assert(result.instructions == 3);
    }

    return 0;
}
