package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.AddressingMode.*;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Mnemonic.*;

/**
 * The opcode table of the 6502. It includes the unofficial opcodes, which some games use, except for the ones that
 * stop the processor.
 * Still unknown are the twelve that halt the processor and four whose result depends on analog effects
 * ($8B, $93, $9B and $9F).
 */
public final class Opcodes {

    private static final int BYTE_MASK = 0xFF;
    private final static InstructionMetadata[] OPCODES = new InstructionMetadata[256];

    private Opcodes() {
        // Utility class
    }

    public static InstructionMetadata getInstructionMetadata(int opcode) {
        return OPCODES[opcode & BYTE_MASK];
    }

    static {
        // ADC
        OPCODES[0x69] = new InstructionMetadata(ADC, IMMEDIATE);
        OPCODES[0x65] = new InstructionMetadata(ADC, ZERO_PAGE);
        OPCODES[0x75] = new InstructionMetadata(ADC, ZERO_PAGE_X);
        OPCODES[0x6D] = new InstructionMetadata(ADC, ABSOLUTE);
        OPCODES[0x7D] = new InstructionMetadata(ADC, ABSOLUTE_X);
        OPCODES[0x79] = new InstructionMetadata(ADC, ABSOLUTE_Y);
        OPCODES[0x61] = new InstructionMetadata(ADC, INDEXED_INDIRECT);
        OPCODES[0x71] = new InstructionMetadata(ADC, INDIRECT_INDEXED);

        // AND
        OPCODES[0x29] = new InstructionMetadata(AND, IMMEDIATE);
        OPCODES[0x25] = new InstructionMetadata(AND, ZERO_PAGE);
        OPCODES[0x35] = new InstructionMetadata(AND, ZERO_PAGE_X);
        OPCODES[0x2D] = new InstructionMetadata(AND, ABSOLUTE);
        OPCODES[0x3D] = new InstructionMetadata(AND, ABSOLUTE_X);
        OPCODES[0x39] = new InstructionMetadata(AND, ABSOLUTE_Y);
        OPCODES[0x21] = new InstructionMetadata(AND, INDEXED_INDIRECT);
        OPCODES[0x31] = new InstructionMetadata(AND, INDIRECT_INDEXED);

        // ASL
        OPCODES[0x0A] = new InstructionMetadata(ASL, ACCUMULATOR);
        OPCODES[0x06] = new InstructionMetadata(ASL, ZERO_PAGE);
        OPCODES[0x16] = new InstructionMetadata(ASL, ZERO_PAGE_X);
        OPCODES[0x0E] = new InstructionMetadata(ASL, ABSOLUTE);
        OPCODES[0x1E] = new InstructionMetadata(ASL, ABSOLUTE_X);

        // BCC, BCS, BEQ, BMI, BNE, BPL, BVC, BVS
        OPCODES[0x90] = new InstructionMetadata(BCC, RELATIVE);
        OPCODES[0xB0] = new InstructionMetadata(BCS, RELATIVE);
        OPCODES[0xF0] = new InstructionMetadata(BEQ, RELATIVE);
        OPCODES[0x30] = new InstructionMetadata(BMI, RELATIVE);
        OPCODES[0xD0] = new InstructionMetadata(BNE, RELATIVE);
        OPCODES[0x10] = new InstructionMetadata(BPL, RELATIVE);
        OPCODES[0x50] = new InstructionMetadata(BVC, RELATIVE);
        OPCODES[0x70] = new InstructionMetadata(BVS, RELATIVE);

        // BIT
        OPCODES[0x24] = new InstructionMetadata(BIT, ZERO_PAGE);
        OPCODES[0x2C] = new InstructionMetadata(BIT, ABSOLUTE);

        // BRK
        OPCODES[0x00] = new InstructionMetadata(BRK, IMPLIED);

        // CLC, CLD, CLI, CLV, SEC, SED, SEI
        OPCODES[0x18] = new InstructionMetadata(CLC, IMPLIED);
        OPCODES[0xD8] = new InstructionMetadata(CLD, IMPLIED);
        OPCODES[0x58] = new InstructionMetadata(CLI, IMPLIED);
        OPCODES[0xB8] = new InstructionMetadata(CLV, IMPLIED);
        OPCODES[0x38] = new InstructionMetadata(SEC, IMPLIED);
        OPCODES[0xF8] = new InstructionMetadata(SED, IMPLIED);
        OPCODES[0x78] = new InstructionMetadata(SEI, IMPLIED);

        // CMP
        OPCODES[0xC9] = new InstructionMetadata(CMP, IMMEDIATE);
        OPCODES[0xC5] = new InstructionMetadata(CMP, ZERO_PAGE);
        OPCODES[0xD5] = new InstructionMetadata(CMP, ZERO_PAGE_X);
        OPCODES[0xCD] = new InstructionMetadata(CMP, ABSOLUTE);
        OPCODES[0xDD] = new InstructionMetadata(CMP, ABSOLUTE_X);
        OPCODES[0xD9] = new InstructionMetadata(CMP, ABSOLUTE_Y);
        OPCODES[0xC1] = new InstructionMetadata(CMP, INDEXED_INDIRECT);
        OPCODES[0xD1] = new InstructionMetadata(CMP, INDIRECT_INDEXED);

        // CPX
        OPCODES[0xE0] = new InstructionMetadata(CPX, IMMEDIATE);
        OPCODES[0xE4] = new InstructionMetadata(CPX, ZERO_PAGE);
        OPCODES[0xEC] = new InstructionMetadata(CPX, ABSOLUTE);

        // CPY
        OPCODES[0xC0] = new InstructionMetadata(CPY, IMMEDIATE);
        OPCODES[0xC4] = new InstructionMetadata(CPY, ZERO_PAGE);
        OPCODES[0xCC] = new InstructionMetadata(CPY, ABSOLUTE);

        // DEC
        OPCODES[0xC6] = new InstructionMetadata(DEC, ZERO_PAGE);
        OPCODES[0xD6] = new InstructionMetadata(DEC, ZERO_PAGE_X);
        OPCODES[0xCE] = new InstructionMetadata(DEC, ABSOLUTE);
        OPCODES[0xDE] = new InstructionMetadata(DEC, ABSOLUTE_X);

        // DEX, DEY, INX, INY
        OPCODES[0xCA] = new InstructionMetadata(DEX, IMPLIED);
        OPCODES[0x88] = new InstructionMetadata(DEY, IMPLIED);
        OPCODES[0xE8] = new InstructionMetadata(INX, IMPLIED);
        OPCODES[0xC8] = new InstructionMetadata(INY, IMPLIED);

        // EOR
        OPCODES[0x49] = new InstructionMetadata(EOR, IMMEDIATE);
        OPCODES[0x45] = new InstructionMetadata(EOR, ZERO_PAGE);
        OPCODES[0x55] = new InstructionMetadata(EOR, ZERO_PAGE_X);
        OPCODES[0x4D] = new InstructionMetadata(EOR, ABSOLUTE);
        OPCODES[0x5D] = new InstructionMetadata(EOR, ABSOLUTE_X);
        OPCODES[0x59] = new InstructionMetadata(EOR, ABSOLUTE_Y);
        OPCODES[0x41] = new InstructionMetadata(EOR, INDEXED_INDIRECT);
        OPCODES[0x51] = new InstructionMetadata(EOR, INDIRECT_INDEXED);

        // INC
        OPCODES[0xE6] = new InstructionMetadata(INC, ZERO_PAGE);
        OPCODES[0xF6] = new InstructionMetadata(INC, ZERO_PAGE_X);
        OPCODES[0xEE] = new InstructionMetadata(INC, ABSOLUTE);
        OPCODES[0xFE] = new InstructionMetadata(INC, ABSOLUTE_X);

        // JMP, JSR
        OPCODES[0x4C] = new InstructionMetadata(JMP, ABSOLUTE);
        OPCODES[0x6C] = new InstructionMetadata(JMP, INDIRECT);
        OPCODES[0x20] = new InstructionMetadata(JSR, ABSOLUTE);

        // LDA
        OPCODES[0xA9] = new InstructionMetadata(LDA, IMMEDIATE);
        OPCODES[0xA5] = new InstructionMetadata(LDA, ZERO_PAGE);
        OPCODES[0xB5] = new InstructionMetadata(LDA, ZERO_PAGE_X);
        OPCODES[0xAD] = new InstructionMetadata(LDA, ABSOLUTE);
        OPCODES[0xBD] = new InstructionMetadata(LDA, ABSOLUTE_X);
        OPCODES[0xB9] = new InstructionMetadata(LDA, ABSOLUTE_Y);
        OPCODES[0xA1] = new InstructionMetadata(LDA, INDEXED_INDIRECT);
        OPCODES[0xB1] = new InstructionMetadata(LDA, INDIRECT_INDEXED);

        // LDX
        OPCODES[0xA2] = new InstructionMetadata(LDX, IMMEDIATE);
        OPCODES[0xA6] = new InstructionMetadata(LDX, ZERO_PAGE);
        OPCODES[0xB6] = new InstructionMetadata(LDX, ZERO_PAGE_Y);
        OPCODES[0xAE] = new InstructionMetadata(LDX, ABSOLUTE);
        OPCODES[0xBE] = new InstructionMetadata(LDX, ABSOLUTE_Y);

        // LDY
        OPCODES[0xA0] = new InstructionMetadata(LDY, IMMEDIATE);
        OPCODES[0xA4] = new InstructionMetadata(LDY, ZERO_PAGE);
        OPCODES[0xB4] = new InstructionMetadata(LDY, ZERO_PAGE_X);
        OPCODES[0xAC] = new InstructionMetadata(LDY, ABSOLUTE);
        OPCODES[0xBC] = new InstructionMetadata(LDY, ABSOLUTE_X);

        // LSR
        OPCODES[0x4A] = new InstructionMetadata(LSR, ACCUMULATOR);
        OPCODES[0x46] = new InstructionMetadata(LSR, ZERO_PAGE);
        OPCODES[0x56] = new InstructionMetadata(LSR, ZERO_PAGE_X);
        OPCODES[0x4E] = new InstructionMetadata(LSR, ABSOLUTE);
        OPCODES[0x5E] = new InstructionMetadata(LSR, ABSOLUTE_X);

        // NOP
        OPCODES[0xEA] = new InstructionMetadata(NOP, IMPLIED);

        // ORA
        OPCODES[0x09] = new InstructionMetadata(ORA, IMMEDIATE);
        OPCODES[0x05] = new InstructionMetadata(ORA, ZERO_PAGE);
        OPCODES[0x15] = new InstructionMetadata(ORA, ZERO_PAGE_X);
        OPCODES[0x0D] = new InstructionMetadata(ORA, ABSOLUTE);
        OPCODES[0x1D] = new InstructionMetadata(ORA, ABSOLUTE_X);
        OPCODES[0x19] = new InstructionMetadata(ORA, ABSOLUTE_Y);
        OPCODES[0x01] = new InstructionMetadata(ORA, INDEXED_INDIRECT);
        OPCODES[0x11] = new InstructionMetadata(ORA, INDIRECT_INDEXED);

        // PHA, PHP, PLA, PLP
        OPCODES[0x48] = new InstructionMetadata(PHA, IMPLIED);
        OPCODES[0x08] = new InstructionMetadata(PHP, IMPLIED);
        OPCODES[0x68] = new InstructionMetadata(PLA, IMPLIED);
        OPCODES[0x28] = new InstructionMetadata(PLP, IMPLIED);

        // ROL
        OPCODES[0x2A] = new InstructionMetadata(ROL, ACCUMULATOR);
        OPCODES[0x26] = new InstructionMetadata(ROL, ZERO_PAGE);
        OPCODES[0x36] = new InstructionMetadata(ROL, ZERO_PAGE_X);
        OPCODES[0x2E] = new InstructionMetadata(ROL, ABSOLUTE);
        OPCODES[0x3E] = new InstructionMetadata(ROL, ABSOLUTE_X);

        // ROR
        OPCODES[0x6A] = new InstructionMetadata(ROR, ACCUMULATOR);
        OPCODES[0x66] = new InstructionMetadata(ROR, ZERO_PAGE);
        OPCODES[0x76] = new InstructionMetadata(ROR, ZERO_PAGE_X);
        OPCODES[0x6E] = new InstructionMetadata(ROR, ABSOLUTE);
        OPCODES[0x7E] = new InstructionMetadata(ROR, ABSOLUTE_X);

        // RTI, RTS
        OPCODES[0x40] = new InstructionMetadata(RTI, IMPLIED);
        OPCODES[0x60] = new InstructionMetadata(RTS, IMPLIED);

        // SBC
        OPCODES[0xE9] = new InstructionMetadata(SBC, IMMEDIATE);
        OPCODES[0xE5] = new InstructionMetadata(SBC, ZERO_PAGE);
        OPCODES[0xF5] = new InstructionMetadata(SBC, ZERO_PAGE_X);
        OPCODES[0xED] = new InstructionMetadata(SBC, ABSOLUTE);
        OPCODES[0xFD] = new InstructionMetadata(SBC, ABSOLUTE_X);
        OPCODES[0xF9] = new InstructionMetadata(SBC, ABSOLUTE_Y);
        OPCODES[0xE1] = new InstructionMetadata(SBC, INDEXED_INDIRECT);
        OPCODES[0xF1] = new InstructionMetadata(SBC, INDIRECT_INDEXED);

        // STA
        OPCODES[0x85] = new InstructionMetadata(STA, ZERO_PAGE);
        OPCODES[0x95] = new InstructionMetadata(STA, ZERO_PAGE_X);
        OPCODES[0x8D] = new InstructionMetadata(STA, ABSOLUTE);
        OPCODES[0x9D] = new InstructionMetadata(STA, ABSOLUTE_X);
        OPCODES[0x99] = new InstructionMetadata(STA, ABSOLUTE_Y);
        OPCODES[0x81] = new InstructionMetadata(STA, INDEXED_INDIRECT);
        OPCODES[0x91] = new InstructionMetadata(STA, INDIRECT_INDEXED);

        // STX, STY
        OPCODES[0x86] = new InstructionMetadata(STX, ZERO_PAGE);
        OPCODES[0x96] = new InstructionMetadata(STX, ZERO_PAGE_Y);
        OPCODES[0x8E] = new InstructionMetadata(STX, ABSOLUTE);
        OPCODES[0x84] = new InstructionMetadata(STY, ZERO_PAGE);
        OPCODES[0x94] = new InstructionMetadata(STY, ZERO_PAGE_X);
        OPCODES[0x8C] = new InstructionMetadata(STY, ABSOLUTE);

        // TAX, TAY, TSX, TXA, TXS, TYA
        OPCODES[0xAA] = new InstructionMetadata(TAX, IMPLIED);
        OPCODES[0xA8] = new InstructionMetadata(TAY, IMPLIED);
        OPCODES[0xBA] = new InstructionMetadata(TSX, IMPLIED);
        OPCODES[0x8A] = new InstructionMetadata(TXA, IMPLIED);
        OPCODES[0x9A] = new InstructionMetadata(TXS, IMPLIED);
        OPCODES[0x98] = new InstructionMetadata(TYA, IMPLIED);

        // --- Unofficial opcodes ---
        // SLO
        OPCODES[0x07] = new InstructionMetadata(SLO, ZERO_PAGE);
        OPCODES[0x17] = new InstructionMetadata(SLO, ZERO_PAGE_X);
        OPCODES[0x0F] = new InstructionMetadata(SLO, ABSOLUTE);
        OPCODES[0x1F] = new InstructionMetadata(SLO, ABSOLUTE_X);
        OPCODES[0x1B] = new InstructionMetadata(SLO, ABSOLUTE_Y);
        OPCODES[0x03] = new InstructionMetadata(SLO, INDEXED_INDIRECT);
        OPCODES[0x13] = new InstructionMetadata(SLO, INDIRECT_INDEXED);

        // RLA
        OPCODES[0x27] = new InstructionMetadata(RLA, ZERO_PAGE);
        OPCODES[0x37] = new InstructionMetadata(RLA, ZERO_PAGE_X);
        OPCODES[0x2F] = new InstructionMetadata(RLA, ABSOLUTE);
        OPCODES[0x3F] = new InstructionMetadata(RLA, ABSOLUTE_X);
        OPCODES[0x3B] = new InstructionMetadata(RLA, ABSOLUTE_Y);
        OPCODES[0x23] = new InstructionMetadata(RLA, INDEXED_INDIRECT);
        OPCODES[0x33] = new InstructionMetadata(RLA, INDIRECT_INDEXED);

        // SRE
        OPCODES[0x47] = new InstructionMetadata(SRE, ZERO_PAGE);
        OPCODES[0x57] = new InstructionMetadata(SRE, ZERO_PAGE_X);
        OPCODES[0x4F] = new InstructionMetadata(SRE, ABSOLUTE);
        OPCODES[0x5F] = new InstructionMetadata(SRE, ABSOLUTE_X);
        OPCODES[0x5B] = new InstructionMetadata(SRE, ABSOLUTE_Y);
        OPCODES[0x43] = new InstructionMetadata(SRE, INDEXED_INDIRECT);
        OPCODES[0x53] = new InstructionMetadata(SRE, INDIRECT_INDEXED);

        // RRA
        OPCODES[0x67] = new InstructionMetadata(RRA, ZERO_PAGE);
        OPCODES[0x77] = new InstructionMetadata(RRA, ZERO_PAGE_X);
        OPCODES[0x6F] = new InstructionMetadata(RRA, ABSOLUTE);
        OPCODES[0x7F] = new InstructionMetadata(RRA, ABSOLUTE_X);
        OPCODES[0x7B] = new InstructionMetadata(RRA, ABSOLUTE_Y);
        OPCODES[0x63] = new InstructionMetadata(RRA, INDEXED_INDIRECT);
        OPCODES[0x73] = new InstructionMetadata(RRA, INDIRECT_INDEXED);

        // DCP
        OPCODES[0xC7] = new InstructionMetadata(DCP, ZERO_PAGE);
        OPCODES[0xD7] = new InstructionMetadata(DCP, ZERO_PAGE_X);
        OPCODES[0xCF] = new InstructionMetadata(DCP, ABSOLUTE);
        OPCODES[0xDF] = new InstructionMetadata(DCP, ABSOLUTE_X);
        OPCODES[0xDB] = new InstructionMetadata(DCP, ABSOLUTE_Y);
        OPCODES[0xC3] = new InstructionMetadata(DCP, INDEXED_INDIRECT);
        OPCODES[0xD3] = new InstructionMetadata(DCP, INDIRECT_INDEXED);

        // ISB
        OPCODES[0xE7] = new InstructionMetadata(ISB, ZERO_PAGE);
        OPCODES[0xF7] = new InstructionMetadata(ISB, ZERO_PAGE_X);
        OPCODES[0xEF] = new InstructionMetadata(ISB, ABSOLUTE);
        OPCODES[0xFF] = new InstructionMetadata(ISB, ABSOLUTE_X);
        OPCODES[0xFB] = new InstructionMetadata(ISB, ABSOLUTE_Y);
        OPCODES[0xE3] = new InstructionMetadata(ISB, INDEXED_INDIRECT);
        OPCODES[0xF3] = new InstructionMetadata(ISB, INDIRECT_INDEXED);

        // LAX
        OPCODES[0xAB] = new InstructionMetadata(LAX, IMMEDIATE);
        OPCODES[0xA7] = new InstructionMetadata(LAX, ZERO_PAGE);
        OPCODES[0xB7] = new InstructionMetadata(LAX, ZERO_PAGE_Y);
        OPCODES[0xAF] = new InstructionMetadata(LAX, ABSOLUTE);
        OPCODES[0xBF] = new InstructionMetadata(LAX, ABSOLUTE_Y);
        OPCODES[0xA3] = new InstructionMetadata(LAX, INDEXED_INDIRECT);
        OPCODES[0xB3] = new InstructionMetadata(LAX, INDIRECT_INDEXED);

        // SAX
        OPCODES[0x87] = new InstructionMetadata(SAX, ZERO_PAGE);
        OPCODES[0x97] = new InstructionMetadata(SAX, ZERO_PAGE_Y);
        OPCODES[0x8F] = new InstructionMetadata(SAX, ABSOLUTE);
        OPCODES[0x83] = new InstructionMetadata(SAX, INDEXED_INDIRECT);

        // NOP
        OPCODES[0x1A] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0x3A] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0x5A] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0x7A] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0xDA] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0xFA] = new InstructionMetadata(NOP, IMPLIED);
        OPCODES[0x80] = new InstructionMetadata(NOP, IMMEDIATE);
        OPCODES[0x82] = new InstructionMetadata(NOP, IMMEDIATE);
        OPCODES[0x89] = new InstructionMetadata(NOP, IMMEDIATE);
        OPCODES[0xC2] = new InstructionMetadata(NOP, IMMEDIATE);
        OPCODES[0xE2] = new InstructionMetadata(NOP, IMMEDIATE);
        OPCODES[0x04] = new InstructionMetadata(NOP, ZERO_PAGE);
        OPCODES[0x44] = new InstructionMetadata(NOP, ZERO_PAGE);
        OPCODES[0x64] = new InstructionMetadata(NOP, ZERO_PAGE);
        OPCODES[0x14] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0x34] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0x54] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0x74] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0xD4] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0xF4] = new InstructionMetadata(NOP, ZERO_PAGE_X);
        OPCODES[0x0C] = new InstructionMetadata(NOP, ABSOLUTE);
        OPCODES[0x1C] = new InstructionMetadata(NOP, ABSOLUTE_X);
        OPCODES[0x3C] = new InstructionMetadata(NOP, ABSOLUTE_X);
        OPCODES[0x5C] = new InstructionMetadata(NOP, ABSOLUTE_X);
        OPCODES[0x7C] = new InstructionMetadata(NOP, ABSOLUTE_X);
        OPCODES[0xDC] = new InstructionMetadata(NOP, ABSOLUTE_X);
        OPCODES[0xFC] = new InstructionMetadata(NOP, ABSOLUTE_X);

        // SBC
        OPCODES[0xEB] = new InstructionMetadata(SBC, IMMEDIATE);

        // ANC
        OPCODES[0x0B] = new InstructionMetadata(ANC, IMMEDIATE);
        OPCODES[0x2B] = new InstructionMetadata(ANC, IMMEDIATE);

        // ALR
        OPCODES[0x4B] = new InstructionMetadata(ALR, IMMEDIATE);

        // ARR
        OPCODES[0x6B] = new InstructionMetadata(ARR, IMMEDIATE);

        // AXS
        OPCODES[0xCB] = new InstructionMetadata(AXS, IMMEDIATE);

        // LAS
        OPCODES[0xBB] = new InstructionMetadata(LAS, ABSOLUTE_Y);

        // ANE
        OPCODES[0x8B] = new InstructionMetadata(ANE, IMMEDIATE);

        // SHA
        OPCODES[0x9F] = new InstructionMetadata(SHA, ABSOLUTE_Y);
        OPCODES[0x93] = new InstructionMetadata(SHA, INDIRECT_INDEXED);

        // SHS
        OPCODES[0x9B] = new InstructionMetadata(SHS, ABSOLUTE_Y);

        // SHX
        OPCODES[0x9E] = new InstructionMetadata(SHX, ABSOLUTE_Y);

        // SHY
        OPCODES[0x9C] = new InstructionMetadata(SHY, ABSOLUTE_X);

        for (int i = 0; i < OPCODES.length; i++) {
            if (OPCODES[i] == null) {
                OPCODES[i] = new InstructionMetadata(Mnemonic.UNKNOWN, AddressingMode.UNKNOWN);
            }
        }
    }
}

