package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.tengen;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.ScanlineClock;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 64: the Tengen RAMBO-1, used by Klax and Shinobi. Like an MMC3 with more banks, whose counter can also count CPU
 * cycles.
 */
final class Rambo1Mapper extends BankedMapper {

    private static final int REGISTER_COUNT = 16;
    private static final int PRG_SWAPPED = 0x40;
    private static final int SMALL_CHR_BANKS = 0x20;
    private static final int CHR_INVERTED = 0x80;
    private static final int CYCLES_PER_COUNT = 4;
    private static final int SCANLINE_IRQ_DELAY = 3;
    private static final int CYCLE_IRQ_DELAY = 1;

    private final ScanlineClock scanlines = new ScanlineClock();
    private final int[] banks = new int[REGISTER_COUNT];
    private int selected;
    private int latch;
    private int counter;
    private int prescaler;
    private int delay;
    private boolean reload;
    private boolean cycleMode;
    private boolean lastCycleCount;
    private boolean irqEnabled;
    private boolean irqPending;

    Rambo1Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        for (int bank = 0; bank < REGISTER_COUNT; bank++) {
            banks[bank] = 0;
        }
        selected = 0;
        latch = 0;
        counter = 0;
        prescaler = 0;
        delay = 0;
        reload = false;
        cycleMode = false;
        lastCycleCount = false;
        irqEnabled = false;
        irqPending = false;
        mapPrg(3, 1, LAST_BANK);
        mapBanks();
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address & 0xE001) {
            case 0x8000 -> {
                selected = value;
                mapBanks();
            }
            case 0x8001 -> {
                banks[selected & 0x0F] = value;
                mapBanks();
            }
            case 0xA000 -> setMirroringMode((value & 1) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
            case 0xC000 -> latch = value;
            case 0xC001 -> selectCounterMode((value & 1) != 0);
            case 0xE000 -> {
                irqEnabled = false;
                irqPending = false;
            }
            case 0xE001 -> irqEnabled = true;
            default -> { }
        }
    }

    private void mapBanks() {
        boolean swapped = (selected & PRG_SWAPPED) != 0;
        mapPrg(0, 1, swapped ? banks[0xF] : banks[6]);
        mapPrg(1, 1, swapped ? banks[6] : banks[7]);
        mapPrg(2, 1, swapped ? banks[7] : banks[0xF]);

        int half = CHR_WINDOWS / 2;
        int large = (selected & CHR_INVERTED) != 0 ? half : 0;
        if ((selected & SMALL_CHR_BANKS) != 0) {
            mapChr(large, 1, banks[0]);
            mapChr(large + 1, 1, banks[8]);
            mapChr(large + 2, 1, banks[1]);
            mapChr(large + 3, 1, banks[9]);
        } else {
            mapChr(large, 2, banks[0] >> 1);
            mapChr(large + 2, 2, banks[1] >> 1);
        }
        for (int window = 0; window < half; window++) {
            mapChr(half - large + window, 1, banks[2 + window]);
        }
    }

    /** The count of cycles that is under way when the game leaves that mode still reaches the counter. */
    private void selectCounterMode(boolean cycles) {
        lastCycleCount |= cycleMode && !cycles;
        cycleMode = cycles;
        reload = true;
        if (cycles) {
            prescaler = 0;
        }
    }

    @Override
    public void onPpuAddress(int address, long dot) {
        if (scanlines.sees(address, dot) && !cycleMode) {
            count(SCANLINE_IRQ_DELAY);
        }
    }

    @Override
    public void clock() {
        if (delay > 0) {
            delay--;
            irqPending |= delay == 0;
        }
        if (cycleMode || lastCycleCount) {
            prescaler = (prescaler + 1) % CYCLES_PER_COUNT;
            if (prescaler == 0) {
                count(CYCLE_IRQ_DELAY);
                lastCycleCount = false;
            }
        }
    }

    /** After the game asks to reload it, the counter takes one more step than usual, or none with the lowest values. */
    private void count(int irqDelay) {
        if (reload) {
            counter = latch <= 1 ? latch : latch + 1 & 0xFF;
            reload = false;
        } else if (counter == 0) {
            counter = latch;
        } else {
            counter--;
        }
        if (counter == 0 && irqEnabled) {
            delay = irqDelay;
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
        state.sync(banks);
        selected = state.sync(selected);
        latch = state.sync(latch);
        counter = state.sync(counter);
        prescaler = state.sync(prescaler);
        delay = state.sync(delay);
        reload = state.sync(reload);
        cycleMode = state.sync(cycleMode);
        lastCycleCount = state.sync(lastCycleCount);
        irqEnabled = state.sync(irqEnabled);
        irqPending = state.sync(irqPending);
    }
}
