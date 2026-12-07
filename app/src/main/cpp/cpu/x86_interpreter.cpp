#include "x86_interpreter.h"

namespace pcgame::cpu {
namespace {
template <typename T>
bool read_imm(std::span<const std::uint8_t> code, std::size_t& ip, T& out) {
    if (ip > code.size() || code.size() - ip < sizeof(T)) return false;
    out = 0;
    for (std::size_t i = 0; i < sizeof(T); ++i)
        out |= static_cast<T>(code[ip++]) << (i * 8U);
    return true;
}
}

Result execute(Mode mode, std::span<const std::uint8_t> code, State& state, std::size_t max_instructions) {
    std::size_t ip = 0;
    std::size_t count = 0;
    state.halted = false;
    while (ip < code.size() && count < max_instructions) {
        std::uint8_t opcode = code[ip++];
        ++count;
        if (opcode == 0x90) continue;
        if (opcode == 0xF4) { state.halted = true; state.rip = ip; return {StopReason::Halted, count, "HLT"}; }
        if (opcode == 0xC3) { state.rip = ip; return {StopReason::Returned, count, "RET"}; }

        bool rex_w = false;
        if (mode == Mode::X86_64 && opcode >= 0x48 && opcode <= 0x4F) {
            rex_w = (opcode & 0x08U) != 0;
            if (ip >= code.size()) return {StopReason::TruncatedInstruction, count, "Missing opcode after REX"};
            opcode = code[ip++];
        }
        if (opcode >= 0xB8 && opcode <= 0xBF) {
            if (opcode != 0xB8) return {StopReason::UnsupportedOpcode, count, "Only accumulator MOV is implemented"};
            if (mode == Mode::X86_64 && rex_w) {
                std::uint64_t imm = 0;
                if (!read_imm(code, ip, imm)) return {StopReason::TruncatedInstruction, count, "Truncated MOV imm64"};
                state.rax = imm;
            } else {
                std::uint32_t imm = 0;
                if (!read_imm(code, ip, imm)) return {StopReason::TruncatedInstruction, count, "Truncated MOV imm32"};
                state.rax = imm;
            }
            continue;
        }
        if (opcode == 0x05) {
            std::uint32_t imm = 0;
            if (!read_imm(code, ip, imm)) return {StopReason::TruncatedInstruction, count, "Truncated ADD immediate"};
            if (mode == Mode::X86_64 && rex_w)
                state.rax += static_cast<std::int64_t>(static_cast<std::int32_t>(imm));
            else
                state.rax = static_cast<std::uint32_t>(state.rax + imm);
            continue;
        }
        return {StopReason::UnsupportedOpcode, count, "Unsupported opcode"};
    }
    state.rip = ip;
    if (count >= max_instructions) return {StopReason::StepLimit, count, "Instruction budget exhausted"};
    return {StopReason::Returned, count, "End of input"};
}
}
