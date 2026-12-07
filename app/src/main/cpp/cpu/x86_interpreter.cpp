#include "x86_interpreter.h"

#include <limits>
#include <type_traits>

namespace pcgame::cpu {
namespace {

constexpr std::uint64_t kStatusFlags =
    flag::Carry | flag::Parity | flag::Zero | flag::Sign | flag::Overflow;

struct Decoder {
    std::span<const std::uint8_t> bytes;
    std::size_t ip{0};

    bool read8(std::uint8_t& value) {
        if (ip >= bytes.size()) return false;
        value = bytes[ip++];
        return true;
    }

    template <typename T>
    bool read(T& value) {
        static_assert(std::is_unsigned_v<T>);
        if (ip > bytes.size() || bytes.size() - ip < sizeof(T)) return false;
        value = 0;
        for (std::size_t i = 0; i < sizeof(T); ++i) {
            value |= static_cast<T>(bytes[ip++]) << (i * 8U);
        }
        return true;
    }
};

std::uint64_t width_mask(unsigned bits) {
    return bits == 64U ? std::numeric_limits<std::uint64_t>::max()
                       : ((1ULL << bits) - 1ULL);
}

bool even_parity(std::uint8_t value) {
    value ^= static_cast<std::uint8_t>(value >> 4U);
    value &= 0x0FU;
    return ((0x6996U >> value) & 1U) == 0U;
}

void set_szp(State& state, std::uint64_t value, unsigned bits) {
    const std::uint64_t mask = width_mask(bits);
    const std::uint64_t result = value & mask;
    state.rflags &= ~(flag::Zero | flag::Sign | flag::Parity);
    if (result == 0) state.rflags |= flag::Zero;
    if ((result & (1ULL << (bits - 1U))) != 0) state.rflags |= flag::Sign;
    if (even_parity(static_cast<std::uint8_t>(result))) state.rflags |= flag::Parity;
}

std::uint64_t add(State& state, std::uint64_t lhs, std::uint64_t rhs, unsigned bits) {
    const std::uint64_t mask = width_mask(bits);
    lhs &= mask;
    rhs &= mask;
    const std::uint64_t result = (lhs + rhs) & mask;
    const bool carry = bits == 64U ? result < lhs : (lhs + rhs) > mask;
    const std::uint64_t sign = 1ULL << (bits - 1U);
    const bool overflow = ((~(lhs ^ rhs) & (lhs ^ result)) & sign) != 0;
    state.rflags &= ~(kStatusFlags);
    if (carry) state.rflags |= flag::Carry;
    if (overflow) state.rflags |= flag::Overflow;
    set_szp(state, result, bits);
    return result;
}

std::uint64_t subtract(State& state, std::uint64_t lhs, std::uint64_t rhs,
                       unsigned bits, bool store_result) {
    const std::uint64_t mask = width_mask(bits);
    lhs &= mask;
    rhs &= mask;
    const std::uint64_t result = (lhs - rhs) & mask;
    const bool borrow = lhs < rhs;
    const std::uint64_t sign = 1ULL << (bits - 1U);
    const bool overflow = (((lhs ^ rhs) & (lhs ^ result)) & sign) != 0;
    state.rflags &= ~kStatusFlags;
    if (borrow) state.rflags |= flag::Carry;
    if (overflow) state.rflags |= flag::Overflow;
    set_szp(state, result, bits);
    return store_result ? result : lhs;
}

void logical_flags(State& state, std::uint64_t result, unsigned bits) {
    state.rflags &= ~kStatusFlags;
    set_szp(state, result, bits);
}

void write_reg(State& state, unsigned index, std::uint64_t value, unsigned bits) {
    if (bits == 32U) state.gpr[index] = static_cast<std::uint32_t>(value);
    else if (bits == 64U) state.gpr[index] = value;
    else state.gpr[index] = (state.gpr[index] & ~width_mask(bits)) | (value & width_mask(bits));
}

Result finish(State& state, Decoder& decoder, StopReason reason,
              std::size_t count, const char* message) {
    state.rip = decoder.ip;
    return {reason, count, message};
}

} // namespace

Result execute(Mode mode, std::span<const std::uint8_t> code, State& state,
               std::size_t max_instructions) {
    Decoder decoder{code};
    std::size_t count = 0;
    state.halted = false;
    const bool is64 = mode == Mode::X86_64;

    while (decoder.ip < code.size() && count < max_instructions) {
        const std::size_t instruction_start = decoder.ip;
        std::uint8_t opcode = 0;
        if (!decoder.read8(opcode))
            return finish(state, decoder, StopReason::TruncatedInstruction, count, "Missing opcode");

        bool rex_w = false;
        unsigned rex_r = 0;
        unsigned rex_b = 0;
        if (is64 && opcode >= 0x40U && opcode <= 0x4FU) {
            rex_w = (opcode & 0x08U) != 0;
            rex_r = (opcode >> 2U) & 1U;
            rex_b = opcode & 1U;
            if (!decoder.read8(opcode))
                return finish(state, decoder, StopReason::TruncatedInstruction, count, "Missing opcode after REX");
        }
        ++count;
        const unsigned bits = is64 ? (rex_w ? 64U : 32U) : 32U;
        const std::uint64_t mask = width_mask(bits);

        if (opcode == 0x90U) continue;
        if (opcode == 0xF4U) {
            state.halted = true;
            return finish(state, decoder, StopReason::Halted, count, "Guest HLT");
        }
        if (opcode == 0xC3U)
            return finish(state, decoder, StopReason::Returned, count, "Guest RET (stack return not modelled)");

        if (opcode >= 0xB8U && opcode <= 0xBFU) {
            const unsigned reg = static_cast<unsigned>(opcode - 0xB8U) + rex_b * 8U;
            if (reg >= (is64 ? 16U : 8U))
                return finish(state, decoder, StopReason::InvalidInstruction, count, "Register index out of range");
            if (bits == 64U) {
                std::uint64_t immediate = 0;
                if (!decoder.read(immediate))
                    return finish(state, decoder, StopReason::TruncatedInstruction, count, "Truncated MOV imm64");
                state.gpr[reg] = immediate;
            } else {
                std::uint32_t immediate = 0;
                if (!decoder.read(immediate))
                    return finish(state, decoder, StopReason::TruncatedInstruction, count, "Truncated MOV imm32");
                write_reg(state, reg, immediate, 32U);
            }
            continue;
        }

        if (opcode == 0x05U || opcode == 0x2DU || opcode == 0x3DU) {
            std::uint32_t immediate = 0;
            if (!decoder.read(immediate))
                return finish(state, decoder, StopReason::TruncatedInstruction, count, "Truncated accumulator immediate");
            const std::uint64_t lhs = state.gpr[0] & mask;
            const std::uint64_t rhs = bits == 64U
                ? static_cast<std::uint64_t>(static_cast<std::int64_t>(static_cast<std::int32_t>(immediate)))
                : immediate;
            if (opcode == 0x05U) write_reg(state, 0, add(state, lhs, rhs, bits), bits);
            else if (opcode == 0x2DU) write_reg(state, 0, subtract(state, lhs, rhs, bits, true), bits);
            else (void)subtract(state, lhs, rhs, bits, false);
            continue;
        }

        if (opcode == 0x31U || opcode == 0x89U || opcode == 0x8BU) {
            std::uint8_t modrm = 0;
            if (!decoder.read8(modrm))
                return finish(state, decoder, StopReason::TruncatedInstruction, count, "Truncated ModRM");
            const unsigned mod = modrm >> 6U;
            const unsigned reg = ((modrm >> 3U) & 7U) + rex_r * 8U;
            const unsigned rm = (modrm & 7U) + rex_b * 8U;
            if (mod != 3U)
                return finish(state, decoder, StopReason::UnsupportedAddressing, count, "Memory ModRM addressing is not implemented");
            if (reg >= (is64 ? 16U : 8U) || rm >= (is64 ? 16U : 8U))
                return finish(state, decoder, StopReason::InvalidInstruction, count, "Register index out of range");
            if (opcode == 0x31U) {
                const std::uint64_t result = (state.gpr[rm] ^ state.gpr[reg]) & mask;
                write_reg(state, rm, result, bits);
                logical_flags(state, result, bits);
            } else if (opcode == 0x89U) {
                write_reg(state, rm, state.gpr[reg], bits);
            } else {
                write_reg(state, reg, state.gpr[rm], bits);
            }
            continue;
        }

        if (opcode == 0x74U || opcode == 0x75U) {
            std::uint8_t raw_displacement = 0;
            if (!decoder.read8(raw_displacement))
                return finish(state, decoder, StopReason::TruncatedInstruction, count, "Truncated short branch");
            const bool zero = (state.rflags & flag::Zero) != 0;
            const bool take = opcode == 0x74U ? zero : !zero;
            if (take) {
                const auto displacement = static_cast<std::int8_t>(raw_displacement);
                const std::int64_t target = static_cast<std::int64_t>(decoder.ip) + displacement;
                if (target < 0 || static_cast<std::uint64_t>(target) > code.size())
                    return finish(state, decoder, StopReason::InvalidInstruction, count, "Branch target outside code buffer");
                decoder.ip = static_cast<std::size_t>(target);
            }
            continue;
        }

        decoder.ip = instruction_start;
        return finish(state, decoder, StopReason::UnsupportedOpcode, count, "Unsupported opcode");
    }

    state.rip = decoder.ip;
    if (count >= max_instructions)
        return {StopReason::StepLimit, count, "Instruction budget exhausted"};
    return {StopReason::Returned, count, "End of code buffer"};
}

} // namespace pcgame::cpu
