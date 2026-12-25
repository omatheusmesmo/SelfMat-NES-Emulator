package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.irem;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 65: the Irem H3001, used by Daiku no Gen-san 2. Its counter counts CPU cycles down and stops at zero.
 */
final class H3001Mapper extends BankedMapper {

    private static final int HIGH_BIT = 0x80;

    private int latch;
    private int counter;
    private boolean counterEnabled;
    private boolean irqPending;

    H3001Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        latch = 0;
        counter = 0;
        counterEnabled = false;
        irqPending = false;
        mapPrg(0, 1, 0);
        mapPrg(1, 1, 1);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address & 0xF007) {
            case 0x8000 -> mapPrg(0, 1, value);
            case 0x9001 -> setMirroringMode((value & HIGH_BIT) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
            case 0x9003 -> {
                counterEnabled = (value & HIGH_BIT) != 0;
                irqPending = false;
            }
            case 0x9004 -> {
                counter = latch;
                irqPending = false;
            }
            case 0x9005 -> latch = latch & 0x00FF | value << 8;
            case 0x9006 -> latch = latch & 0xFF00 | value;
            case 0xA000 -> mapPrg(1, 1, value);
            case 0xC000 -> mapPrg(2, 1, value);
            default -> {
                if (address >> 12 == 0xB) {
                    mapChr(address & 0b111, 1, value);
                }
            }
        }
    }

    @Override
    public void clock() {
        if (counterEnabled && counter > 0) {
            counter--;
            irqPending |= counter == 0;
        }
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        latch = state.sync(latch);
        counter = state.sync(counter);
        counterEnabled = state.sync(counterEnabled);
        irqPending = state.sync(irqPending);
    }
}
