#pragma once
#include <array>
#include <cstddef>
#include <cstdint>
#include <span>
#include <string>

namespace pcgame::cpu {

enum class Mode : std::uint8_t { X86_32, X86_64 };
enum class Register : std::uint8_t {
    RAX, RCX, RDX, RBX, RSP, RBP, RSI, RDI,
    R8, R9, R10, R11, R12, R13, R14, R15
};
enum class StopReason : std::uint8_t {
    Halted, Returned, UnsupportedOpcode, UnsupportedAddressing,
    TruncatedInstruction, InvalidInstruction, StepLimit
};

struct State {
    std::array<std::uint64_t, 16> gpr{};
    std::uint64_t rip{0};
    std::uint64_t rflags{0x2};
    bool halted{false};
};

struct Result {
    StopReason reason;
    std::size_t instructions;
    std::string message;
};

namespace flag {
inline constexpr std::uint64_t Carry = 1ULL << 0;
inline constexpr std::uint64_t Parity = 1ULL << 2;
inline constexpr std::uint64_t Zero = 1ULL << 6;
inline constexpr std::uint64_t Sign = 1ULL << 7;
inline constexpr std::uint64_t Overflow = 1ULL << 11;
}

Result execute(Mode mode, std::span<const std::uint8_t> code, State& state,
               std::size_t max_instructions = 10000);

} // namespace pcgame::cpu
