#pragma once
#include <cstddef>
#include <cstdint>
#include <span>
#include <string>

namespace pcgame::cpu {
enum class Mode : std::uint8_t { X86_32, X86_64 };
enum class StopReason : std::uint8_t { Halted, Returned, UnsupportedOpcode, TruncatedInstruction, StepLimit };
struct State { std::uint64_t rax{0}; std::uint64_t rip{0}; bool halted{false}; };
struct Result { StopReason reason; std::size_t instructions; std::string message; };
Result execute(Mode mode, std::span<const std::uint8_t> code, State& state, std::size_t max_instructions = 10000);
}
