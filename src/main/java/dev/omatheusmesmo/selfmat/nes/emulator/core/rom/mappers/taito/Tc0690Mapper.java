package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.taito;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.ScanlineClock;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 48: the Taito TC0690, used by The Flintstones. A TC0190 with the scanline counter of the MMC3, which works with the
 * opposite of the value and asks for its interrupt some cycles later.
 */
final class Tc0690Mapper extends BankedMapper {

    private static final int IRQ_DELAY = 4;
    private static final int HORIZONTAL = 0x40;

    private final ScanlineClock scanlines = new ScanlineClock();
    private int latch;
    private int counter;
    private int delay;
    private boolean reload;
    private boolean irqEnabled;
    private boolean irqPending;

    Tc0690Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        latch = 0;
        counter = 0;
        delay = 0;
        reload = false;
        irqEnabled = false;
        irqPending = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address & 0xE003) {
            case 0x8000 -> mapPrg(0, 1, value & 0x3F);
            case 0x8001 -> mapPrg(1, 1, value & 0x3F);
            case 0x8002 -> mapChr(0, 2, value);
            case 0x8003 -> mapChr(2, 2, value);
            case 0xA000, 0xA001, 0xA002, 0xA003 -> mapChr(4 + (address & 0b11), 1, value);
            case 0xC000 -> latch = value ^ 0xFF;
            case 0xC001 -> {
                counter = 0;
                reload = true;
            }
            case 0xC002 -> irqEnabled = true;
            case 0xC003 -> {
                irqEnabled = false;
                irqPending = false;
                delay = 0;
            }
            case 0xE000 -> setMirroringMode((value & HORIZONTAL) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
            default -> { }
        }
    }

    @Override
    public void onPpuAddress(int address, long dot) {
        if (!scanlines.sees(address, dot)) {
            return;
        }
        if (counter == 0 || reload) {
            counter = latch;
            reload = false;
        } else {
            counter--;
        }
        if (counter == 0 && irqEnabled && !irqPending && delay == 0) {
            delay = IRQ_DELAY;
        }
    }

    @Override
    public void clock() {
        if (delay > 0) {
            delay--;
            irqPending |= delay == 0;
        }
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        scanlines.sync(state);
        latch = state.sync(latch);
        counter = state.sync(counter);
        delay = state.sync(delay);
        reload = state.sync(reload);
        irqEnabled = state.sync(irqEnabled);
        irqPending = state.sync(irqPending);
    }
}
