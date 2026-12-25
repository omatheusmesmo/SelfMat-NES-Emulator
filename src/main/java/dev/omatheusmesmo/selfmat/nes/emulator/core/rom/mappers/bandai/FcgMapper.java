package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.bandai;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mappers 16, 153 and 159: the FCG and LZ93D50 chips of Bandai, used by the Dragon Ball games. The newer one saves in a
 * serial EEPROM, or in RAM in the board of Famicom Jump II, which has twice as much program. The older one has its
 * registers in the RAM area and writes its counter directly. When the header does not tell the chip, both ways work.
 */
final class FcgMapper extends BankedMapper {

    private static final int BATTERY_RAM_MAPPER = 153;
    private static final int SMALL_EEPROM_MAPPER = 159;
    private static final int OLD_CHIP = 4;
    private static final int NEW_CHIP = 5;
    private static final int SMALL_EEPROM_SIZE = 128;
    private static final int LARGE_EEPROM_SIZE = 256;
    private static final int RAM_ENABLED = 0x20;
    private static final int EEPROM_CLOCK = 0x20;
    private static final int EEPROM_DATA = 0x40;
    private static final int EEPROM_OUTPUT = 0x10;
    private static final int BANKS_PER_HALF = 16;
    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };

    /** Missing in the board that has RAM instead. */
    private final SerialEeprom eeprom;
    private int prgBank;
    private int prgHalves;
    private int latch;
    private int counter;
    private boolean counterEnabled;
    private boolean irqPending;
    private boolean ramEnabled;

    FcgMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        if (mapperNumber == BATTERY_RAM_MAPPER) {
            eeprom = null;
        } else {
            eeprom = new SerialEeprom(mapperNumber == SMALL_EEPROM_MAPPER ? SMALL_EEPROM_SIZE : LARGE_EEPROM_SIZE);
            prgRamData = eeprom.memory();
        }
    }

    @Override
    public void reset() {
        if (eeprom != null) {
            eeprom.reset();
        }
        prgBank = 0;
        prgHalves = 0;
        latch = 0;
        counter = 0;
        counterEnabled = false;
        irqPending = false;
        ramEnabled = false;
        mapChr(0, CHR_WINDOWS, 0);
        mapProgram();
    }

    @Override
    public byte cpuRead(int address) {
        if (address >= CPU_PRG_ROM_START || address < CPU_PRG_RAM_START) {
            return super.cpuRead(address);
        }
        if (eeprom == null) {
            return ramEnabled ? super.cpuRead(address) : (byte) (address >> 8);
        }
        return (byte) (eeprom.output() ? EEPROM_OUTPUT : 0);
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (address >= CPU_PRG_ROM_START) {
            super.cpuWrite(address, data);
        } else if (address >= CPU_PRG_RAM_START) {
            if (eeprom == null && ramEnabled) {
                super.cpuWrite(address, data);
            } else if (isOldChipPossible()) {
                select(address & 0x0F, data & 0xFF);
            }
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        if (mapperNumber != 16 || submapper != OLD_CHIP) {
            select(address & 0x0F, value);
        }
    }

    private boolean isOldChipPossible() {
        return mapperNumber == 16 && submapper != NEW_CHIP;
    }

    private void select(int register, int value) {
        switch (register) {
            case 0x0, 0x1, 0x2, 0x3, 0x4, 0x5, 0x6, 0x7 -> selectPatterns(register, value);
            case 0x8 -> {
                prgBank = value & 0x0F;
                mapProgram();
            }
            case 0x9 -> setMirroringMode(MIRRORING[value & 0b11]);
            case 0xA -> {
                counterEnabled = (value & 1) != 0;
                irqPending = false;
                if (!isOldChipPossible()) {
                    counter = latch;
                }
            }
            case 0xB -> setCounter(0x00FF, value);
            case 0xC -> setCounter(0xFF00, value << 8);
            case 0xD -> {
                ramEnabled = (value & RAM_ENABLED) != 0;
                if (eeprom != null) {
                    eeprom.setLines((value & EEPROM_CLOCK) != 0, (value & EEPROM_DATA) != 0);
                }
            }
            default -> { }
        }
    }

    private void setCounter(int bits, int value) {
        latch = latch & ~bits | value;
        if (isOldChipPossible()) {
            counter = counter & ~bits | value;
        }
    }

    /** The boards with more program than the chip can reach use its pattern banks for the missing bit. */
    private void selectPatterns(int window, int value) {
        if (prgBanks > BANKS_PER_HALF) {
            int bit = 1 << window;
            prgHalves = (value & 1) != 0 ? prgHalves | bit : prgHalves & ~bit;
            mapProgram();
        }
        if (!isChrRam) {
            mapChr(window, 1, value);
        }
    }

    private void mapProgram() {
        int half = prgHalves != 0 ? BANKS_PER_HALF : 0;
        mapPrg(0, 2, half | prgBank);
        mapPrg(2, 2, half | BANKS_PER_HALF - 1);
    }

    @Override
    public void clock() {
        if (counterEnabled) {
            irqPending |= counter == 0;
            counter = counter - 1 & 0xFFFF;
        }
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        if (eeprom != null) {
            eeprom.sync(state);
        }
        prgBank = state.sync(prgBank);
        prgHalves = state.sync(prgHalves);
        latch = state.sync(latch);
        counter = state.sync(counter);
        counterEnabled = state.sync(counterEnabled);
        irqPending = state.sync(irqPending);
        ramEnabled = state.sync(ramEnabled);
    }
}
