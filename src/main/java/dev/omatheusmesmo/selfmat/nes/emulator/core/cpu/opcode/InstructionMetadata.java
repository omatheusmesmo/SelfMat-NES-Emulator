package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode;

public record InstructionMetadata(
        Mnemonic mnemonic,
        AddressingMode addressingMode,
        int cycles
) {
}
