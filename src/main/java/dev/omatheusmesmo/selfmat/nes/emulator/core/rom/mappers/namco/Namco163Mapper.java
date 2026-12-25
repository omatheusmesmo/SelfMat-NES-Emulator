package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 19: the Namco 163, used by Megami Tensei II and Rolling Thunder. Any window of patterns or nametables can show
 * either the ROM or the memory of the console. It counts CPU cycles and makes sound, with a memory of its own that the
 * battery can preserve. That memory is at the end of the program RAM here, so both are saved together.
 */
final class Namco163Mapper extends BankedMapper {

    private static final int PRG_RAM_SIZE = 0x2000;
    private static final int WINDOWS = 12;
    private static final int WINDOW_SIZE = 0x400;
    private static final int FIRST_CONSOLE_BANK = 0xE0;
    private static final int FIRST_NAMETABLE = 8;
    private static final int LOWER_TABLE_IS_ROM = 0x40;
    private static final int UPPER_TABLE_IS_ROM = 0x80;
    private static final int SOUND_DISABLED = 0x40;
    private static final int RAM_KEY = 0x40;
    private static final int RAM_KEY_MASK = 0xF0;
    private static final int RAM_PART_SIZE = 0x800;
    private static final int COUNTER_ENABLED = 0x8000;
    private static final int COUNTER_END = 0xFFFF;

    private final Namco163Audio audio = new Namco163Audio(PRG_RAM_SIZE);
    private final int[] banks = new int[WINDOWS];
    private final byte[] consoleVram = new byte[2 * WINDOW_SIZE];
    private int romTables;
    private int ramProtection;
    private int counter;
    private boolean irqPending;

    Namco163Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        prgRamData = new byte[PRG_RAM_SIZE + Namco163Audio.MEMORY_SIZE];
    }

    @Override
    public void reset() {
        audio.connect(prgRamData, submapper);
        for (int window = 0; window < WINDOWS; window++) {
            banks[window] = window < FIRST_NAMETABLE ? window : FIRST_CONSOLE_BANK | window & 1;
        }
        romTables = LOWER_TABLE_IS_ROM | UPPER_TABLE_IS_ROM;
        ramProtection = 0;
        counter = 0;
        irqPending = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    public byte cpuRead(int address) {
        return switch (address >> 11) {
            case 0x9 -> audio.read();
            case 0xA -> (byte) counter;
            case 0xB -> (byte) (counter >> 8);
            default -> super.cpuRead(address);
        };
    }

    @Override
    public void cpuWrite(int address, byte data) {
        int value = data & 0xFF;
        switch (address >> 11) {
            case 0x9 -> audio.write(data);
            case 0xA -> {
                counter = counter & 0xFF00 | value;
                irqPending = false;
            }
            case 0xB -> {
                counter = counter & 0x00FF | value << 8;
                irqPending = false;
            }
            default -> super.cpuWrite(address, data);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        int register = address >> 11 & 0x0F;
        switch (register) {
            case 0xC -> {
                mapPrg(0, 1, value & 0x3F);
                audio.setDisabled((value & SOUND_DISABLED) != 0);
            }
            case 0xD -> {
                mapPrg(1, 1, value & 0x3F);
                romTables = value;
            }
            case 0xE -> mapPrg(2, 1, value & 0x3F);
            case 0xF -> {
                ramProtection = value;
                audio.setAddress(value);
            }
            default -> selectWindow(register, value);
        }
    }

    private void selectWindow(int window, int value) {
        banks[window] = value;
        if (window < CHR_WINDOWS) {
            mapChr(window, 1, value);
        }
    }

    /** The last banks are the ones of the console, unless the pattern table is told to use the ROM for all of them. */
    private boolean isConsoleBank(int window) {
        if (banks[window] < FIRST_CONSOLE_BANK) {
            return false;
        }
        return window >= FIRST_NAMETABLE || (romTables & (window < CHR_WINDOWS / 2 ? LOWER_TABLE_IS_ROM : UPPER_TABLE_IS_ROM)) == 0;
    }

    private int consoleAddress(int window, int address) {
        return (banks[window] & 1) * WINDOW_SIZE + address % WINDOW_SIZE;
    }

    @Override
    public byte ppuRead(int address) {
        int window = address / WINDOW_SIZE;
        return isConsoleBank(window) ? consoleVram[consoleAddress(window, address)] : super.ppuRead(address);
    }

    @Override
    public void ppuWrite(int address, byte data) {
        int window = address / WINDOW_SIZE;
        if (isConsoleBank(window)) {
            consoleVram[consoleAddress(window, address)] = data;
        } else {
            super.ppuWrite(address, data);
        }
    }

    @Override
    public byte readNametable(int address, byte[] vram) {
        int window = FIRST_NAMETABLE + address / WINDOW_SIZE;
        return isConsoleBank(window) ? consoleVram[consoleAddress(window, address)]
                : chrData[(banks[window] * WINDOW_SIZE + address % WINDOW_SIZE) % chrData.length];
    }

    @Override
    public void writeNametable(int address, byte data, byte[] vram) {
        int window = FIRST_NAMETABLE + address / WINDOW_SIZE;
        if (isConsoleBank(window)) {
            consoleVram[consoleAddress(window, address)] = data;
        }
    }

    @Override
    protected void writePrgRam(int offset, byte data) {
        boolean open = (ramProtection & RAM_KEY_MASK) == RAM_KEY && (ramProtection >> offset / RAM_PART_SIZE & 1) == 0;
        if (open) {
            super.writePrgRam(offset, data);
        }
    }

    @Override
    public void clock() {
        audio.clock();
        if (counter >= COUNTER_ENABLED && counter < COUNTER_END) {
            counter++;
            irqPending |= counter == COUNTER_END;
        }
    }

    @Override
    public double audioLevel() {
        return audio.level();
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        audio.sync(state);
        state.sync(banks);
        state.sync(consoleVram);
        romTables = state.sync(romTables);
        ramProtection = state.sync(ramProtection);
        counter = state.sync(counter);
        irqPending = state.sync(irqPending);
    }
}
