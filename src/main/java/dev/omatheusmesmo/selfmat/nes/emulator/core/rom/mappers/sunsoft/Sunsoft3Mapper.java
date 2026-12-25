package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 67: the Sunsoft-3, used by Fantasy Zone II. Its counter takes its two halves from the same register, one after the
 * other, and stops when it asks for the interrupt.
 */
final class Sunsoft3Mapper extends BankedMapper {

    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };
    private static final int REGISTERS = 0x0800;
    private static final int COUNTER_ENABLED = 0x10;

    private int counter;
    private boolean lowHalfNext;
    private boolean counterEnabled;
    private boolean irqPending;

    Sunsoft3Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        counter = 0;
        lowHalfNext = false;
        counterEnabled = false;
        irqPending = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        if ((address & REGISTERS) == 0) {
            return;
        }
        int register = address >> 12;
        switch (register) {
            case 0x8, 0x9, 0xA, 0xB -> mapChr((register & 0b11) * 2, 2, value);
            case 0xC -> {
                counter = lowHalfNext ? counter & 0xFF00 | value : counter & 0x00FF | value << 8;
                lowHalfNext = !lowHalfNext;
            }
            case 0xD -> {
                counterEnabled = (value & COUNTER_ENABLED) != 0;
                lowHalfNext = false;
                irqPending = false;
            }
            case 0xE -> setMirroringMode(MIRRORING[value & 0b11]);
            default -> mapPrg(0, 2, value & 0x0F);
        }
    }

    @Override
    public void clock() {
        if (!counterEnabled) {
            return;
        }
        if (counter == 0) {
            counterEnabled = false;
            irqPending = true;
        }
        counter = counter - 1 & 0xFFFF;
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        counter = state.sync(counter);
        lowHalfNext = state.sync(lowHalfNext);
        counterEnabled = state.sync(counterEnabled);
        irqPending = state.sync(irqPending);
    }
}
