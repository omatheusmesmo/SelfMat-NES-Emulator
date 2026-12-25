package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.jaleco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 18: the Jaleco SS88006, used by Magic John. All its registers have 4 bits, so each bank takes two writes and the
 * counter four. Only the low part of the counter counts when the game asks for fewer bits.
 */
final class Ss88006Mapper extends BankedMapper {

    private static final MirroringMode[] MIRRORING = {
            MirroringMode.HORIZONTAL, MirroringMode.VERTICAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };
    private static final int PRG_BANKS = 3;
    private static final int RAM_ENABLED = 0b01;
    private static final int RAM_WRITABLE = 0b10;

    private final int[] banks = new int[PRG_BANKS + CHR_WINDOWS];
    private int latch;
    private int counter;
    private int counterBits;
    private boolean counterEnabled;
    private boolean irqPending;
    private int ramControl;

    Ss88006Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        for (int bank = 0; bank < banks.length; bank++) {
            banks[bank] = 0;
        }
        latch = 0;
        counter = 0;
        counterBits = 0xFFFF;
        counterEnabled = false;
        irqPending = false;
        ramControl = 0;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address & 0xF003) {
            case 0x9002 -> ramControl = value;
            case 0x9003, 0xF003 -> { }
            case 0xE000, 0xE001, 0xE002, 0xE003 -> latch = withDigit(latch, address & 0b11, value);
            case 0xF000 -> {
                counter = latch;
                irqPending = false;
            }
            case 0xF001 -> {
                counterEnabled = (value & 1) != 0;
                counterBits = (value & 0x8) != 0 ? 0x000F : (value & 0x4) != 0 ? 0x00FF : (value & 0x2) != 0 ? 0x0FFF : 0xFFFF;
                irqPending = false;
            }
            case 0xF002 -> setMirroringMode(MIRRORING[value & 0b11]);
            default -> writeBank((address >> 12 & 0b111) * 2 + (address >> 1 & 1), address & 1, value);
        }
    }

    private void writeBank(int register, int digit, int value) {
        int bank = register < PRG_BANKS ? register : register - 1;
        banks[bank] = withDigit(banks[bank], digit, value);
        if (bank < PRG_BANKS) {
            mapPrg(bank, 1, banks[bank]);
        } else {
            mapChr(bank - PRG_BANKS, 1, banks[bank]);
        }
    }

    private static int withDigit(int number, int digit, int value) {
        int shift = digit * 4;
        return number & ~(0x0F << shift) | (value & 0x0F) << shift;
    }

    @Override
    protected byte readPrgRam(int offset) {
        return (ramControl & RAM_ENABLED) != 0 ? super.readPrgRam(offset) : (byte) (CPU_PRG_RAM_START + offset >> 8);
    }

    @Override
    protected void writePrgRam(int offset, byte data) {
        if ((ramControl & RAM_ENABLED) != 0 && (ramControl & RAM_WRITABLE) != 0) {
            super.writePrgRam(offset, data);
        }
    }

    @Override
    public void clock() {
        if (counterEnabled) {
            int counting = counter & counterBits;
            irqPending |= counting == 0;
            counter = counter & ~counterBits | counting - 1 & counterBits;
        }
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(banks);
        latch = state.sync(latch);
        counter = state.sync(counter);
        counterBits = state.sync(counterBits);
        counterEnabled = state.sync(counterEnabled);
        irqPending = state.sync(irqPending);
        ramControl = state.sync(ramControl);
    }
}
