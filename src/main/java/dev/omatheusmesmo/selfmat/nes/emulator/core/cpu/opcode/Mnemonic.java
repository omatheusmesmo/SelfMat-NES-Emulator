package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode;

/**
 * The instructions of the 6502, official and unofficial.
 */
public enum Mnemonic {
    ADC, ALR, ANC, AND, ANE, ARR, ASL, AXS, BCC, BCS, BEQ, BIT, BMI,
    BNE, BPL, BRK, BVC, BVS, CLC, CLD, CLI, CLV, CMP, CPX, CPY,
    DCP, DEC, DEX, DEY, EOR, INC, INX, INY, ISB, JMP, JSR, LAS,
    LAX, LDA, LDX, LDY, LSR, NOP, ORA, PHA, PHP, PLA, PLP, RLA,
    ROL, ROR, RRA, RTI, RTS, SAX, SBC, SEC, SED, SEI, SHA, SHS, SHX, SHY,
    SLO, SRE, STA, STX, STY, TAX, TAY, TSX, TXA, TXS, TYA,
    UNKNOWN
}
