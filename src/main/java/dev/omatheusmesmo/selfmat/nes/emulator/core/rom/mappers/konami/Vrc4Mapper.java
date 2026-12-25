package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mappers 21, 22, 23 and 25: the VRC4 and the simpler VRC2, used by Contra, Gradius II and others in Japan. Konami
 * wired the two register lines of the chip to different address lines on each board, so the mapper number says how to
 * find them. Where one number covers two boards, the lines of both are accepted.
 */
public class Vrc4Mapper extends BankedMapper {

    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };
    private static final int VRC2A = 22;
    private static final int FIRST_PATTERN_REGISTER = 0xB;

    private final int lowLines;
    private final int highLines;
    private final VrcIrq irq = new VrcIrq();
    private final int[] patternBanks = new int[CHR_WINDOWS];
    private int programBank;
    private boolean programLayoutSwapped;

    public Vrc4Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        switch (mapperNumber) {
            case 21 -> {
                lowLines = 0x02 | 0x40;
                highLines = 0x04 | 0x80;
            }
            case VRC2A -> {
                lowLines = 0x02;
                highLines = 0x01;
            }
            case 23 -> {
                lowLines = 0x01 | 0x04;
                highLines = 0x02 | 0x08;
            }
            case 25 -> {
                lowLines = 0x02 | 0x08;
                highLines = 0x01 | 0x04;
            }
            default -> throw new IllegalArgumentException("Mapper " + mapperNumber + " is not a VRC2 or VRC4 board");
        }
    }

    @Override
    public void reset() {
        irq.reset();
        programBank = 0;
        programLayoutSwapped = false;
        mapPrg(1, 1, 0);
        mapPrg(3, 1, LAST_BANK);
        showProgramBank();
        for (int window = 0; window < CHR_WINDOWS; window++) {
            patternBanks[window] = 0;
            mapChr(window, 1, 0);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        boolean low = (address & lowLines) != 0;
        boolean high = (address & highLines) != 0;
        int block = address >> 12;
        switch (block) {
            case 0x8 -> {
                programBank = value & 0x1F;
                showProgramBank();
            }
            case 0x9 -> writeLayout(low, high, value);
            case 0xA -> mapPrg(1, 1, value & 0x1F);
            case 0xF -> writeIrq(low, high, value);
            default -> writePatternBank((block - FIRST_PATTERN_REGISTER) * 2 + (high ? 1 : 0), low, value);
        }
    }

    /**
     * The VRC2 only has the lowest mirroring bit. Its games share mapper numbers with those of the VRC4, but the one
     * that writes the other bits (Wai Wai World) sets all of them, which no VRC4 game needs to do.
     */
    private void writeLayout(boolean low, boolean high, int value) {
        if (mapperNumber == VRC2A || !high) {
            boolean onlyLowestBit = mapperNumber == VRC2A || value >= MIRRORING.length;
            setMirroringMode(MIRRORING[onlyLowestBit ? value & 1 : value]);
        } else if (!low) {
            programLayoutSwapped = (value & 0b10) != 0;
            showProgramBank();
        }
    }

    private void showProgramBank() {
        mapPrg(programLayoutSwapped ? 2 : 0, 1, programBank);
        mapPrg(programLayoutSwapped ? 0 : 2, 1, LAST_BANK - 1);
    }

    /**
     * A pattern bank number arrives in two halves. The VRC2 has one bit less, and the VRC2a board also leaves the
     * lowest one disconnected.
     */
    private void writePatternBank(int window, boolean upperHalf, int value) {
        int upperMask = mapperNumber == VRC2A ? 0x0F : 0x1F;
        patternBanks[window] = upperHalf
                ? patternBanks[window] & 0x0F | (value & upperMask) << 4
                : patternBanks[window] & 0x1F0 | value & 0x0F;
        mapChr(window, 1, mapperNumber == VRC2A ? patternBanks[window] >> 1 : patternBanks[window]);
    }

    private void writeIrq(boolean low, boolean high, int value) {
        if (mapperNumber == VRC2A) {
            return;
        }
        if (high) {
            if (low) {
                irq.acknowledge();
            } else {
                irq.writeControl(value);
            }
        } else if (low) {
            irq.setLatchHigh(value);
        } else {
            irq.setLatchLow(value);
        }
    }

    @Override
    public void clock() {
        irq.clock();
    }

    @Override
    public boolean irqPending() {
        return irq.pending();
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        irq.sync(state);
        state.sync(patternBanks);
        programBank = state.sync(programBank);
        programLayoutSwapped = state.sync(programLayoutSwapped);
    }
}
