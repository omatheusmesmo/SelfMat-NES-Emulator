package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 69: the Sunsoft FME-7, used by Batman: Return of the Joker and Gimmick!. One register selects a command and
 * another gives its value. Its interrupt counter counts CPU cycles down.
 * The 5B version of the chip also makes sound.
 */
public class Fme7Mapper extends BankedMapper {

    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };
    private static final int RAM_SELECTED = 0x40;
    private static final int RAM_ENABLED = 0x80;
    private static final int IRQ_ENABLED = 0x01;
    private static final int COUNTER_ENABLED = 0x80;
    private static final int COUNTER_MASK = 0xFFFF;
    private static final int LOW_WINDOW_SIZE = 0x2000;

    private final Sunsoft5bAudio audio = new Sunsoft5bAudio();
    private int command;
    private int lowWindow;
    private int counter;
    private boolean counterEnabled;
    private boolean irqEnabled;
    private boolean irqPending;

    public Fme7Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        audio.reset();
        command = 0;
        lowWindow = 0;
        counter = 0;
        counterEnabled = false;
        irqEnabled = false;
        irqPending = false;
        mapPrg(0, PRG_WINDOWS - 1, 0);
        mapPrg(3, 1, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address >> 13) {
            case 0b100 -> command = value & 0x0F;
            case 0b101 -> execute(value);
            case 0b110 -> audio.select(value);
            default -> audio.write(value);
        }
    }

    private void execute(int value) {
        switch (command) {
            case 0x8 -> lowWindow = value;
            case 0x9, 0xA, 0xB -> mapPrg(command - 0x9, 1, value & 0x3F);
            case 0xC -> setMirroringMode(MIRRORING[value & 0b11]);
            case 0xD -> {
                irqEnabled = (value & IRQ_ENABLED) != 0;
                counterEnabled = (value & COUNTER_ENABLED) != 0;
                irqPending = false;
            }
            case 0xE -> counter = counter & 0xFF00 | value;
            case 0xF -> counter = counter & 0x00FF | value << 8;
            default -> mapChr(command, 1, value);
        }
    }

    /**
     * The window at $6000 shows either a bank of program ROM or the RAM, which can also be disconnected. The bus then
     * keeps its last value, which is normally the high byte of the address.
     */
    @Override
    protected byte readPrgRam(int offset) {
        if ((lowWindow & RAM_SELECTED) == 0) {
            return prgRomData[((lowWindow & 0x3F) * LOW_WINDOW_SIZE + offset) % prgRomData.length];
        }
        return (lowWindow & RAM_ENABLED) != 0 ? super.readPrgRam(offset) : (byte) (CPU_PRG_RAM_START + offset >> 8);
    }

    @Override
    protected void writePrgRam(int offset, byte data) {
        if ((lowWindow & RAM_SELECTED) != 0 && (lowWindow & RAM_ENABLED) != 0) {
            super.writePrgRam(offset, data);
        }
    }

    @Override
    public double audioLevel() {
        return audio.level();
    }

    @Override
    public void clock() {
        audio.clock();
        if (!counterEnabled) {
            return;
        }
        counter = counter - 1 & COUNTER_MASK;
        irqPending |= counter == COUNTER_MASK && irqEnabled;
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        audio.sync(state);
        command = state.sync(command);
        lowWindow = state.sync(lowWindow);
        counter = state.sync(counter);
        counterEnabled = state.sync(counterEnabled);
        irqEnabled = state.sync(irqEnabled);
        irqPending = state.sync(irqPending);
    }
}
