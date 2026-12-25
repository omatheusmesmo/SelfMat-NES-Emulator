package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode;

/**
 * The instructions of the 6502, official and unofficial.
 */
public enum Mnemonic {
    ADC, ALR, ANC, AND, ANE, ARR, ASL(Access.MODIFY), AXS, BCC, BCS, BEQ, BIT, BMI,
    BNE, BPL, BRK, BVC, BVS, CLC, CLD, CLI, CLV, CMP, CPX, CPY,
    DCP(Access.MODIFY), DEC(Access.MODIFY), DEX, DEY, EOR, INC(Access.MODIFY), INX, INY, ISB(Access.MODIFY), JMP, JSR, LAS,
    LAX, LDA, LDX, LDY, LSR(Access.MODIFY), NOP, ORA, PHA, PHP, PLA, PLP, RLA(Access.MODIFY),
    ROL(Access.MODIFY), ROR(Access.MODIFY), RRA(Access.MODIFY), RTI, RTS, SAX(Access.WRITE), SBC, SEC, SED, SEI,
    SHA(Access.WRITE), SHS(Access.WRITE), SHX(Access.WRITE), SHY(Access.WRITE),
    SLO(Access.MODIFY), SRE(Access.MODIFY), STA(Access.WRITE), STX(Access.WRITE), STY(Access.WRITE), TAX, TAY, TSX, TXA, TXS, TYA,
    UNKNOWN;

    /** What an instruction with an operand in memory does to it. */
    public enum Access {
        READ, WRITE, MODIFY
    }

    private final Access access;

    Mnemonic() {
        this(Access.READ);
    }

    Mnemonic(Access access) {
        this.access = access;
    }

    /** Only means something in the addressing modes that lead to a memory address. */
    public Access access() {
        return access;
    }
}
