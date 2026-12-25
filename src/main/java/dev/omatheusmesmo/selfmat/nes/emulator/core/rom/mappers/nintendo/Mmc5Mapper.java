package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Mmc5Audio;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuPhase;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * Mapper 5, the most powerful chip that Nintendo made for the console, used by Castlevania III. It has flexible bank
 * sizes, separate pattern banks for sprites and background, a scanline interrupt, a multiplier, its own sound, and
 * 1 KB of memory that {@link Mmc5Background} uses to improve the background.
 */
public class Mmc5Mapper extends Mapper {

    private static final int REGISTERS_START = 0x5000;
    private static final int EXTENDED_RAM_START = 0x5C00;
    private static final int LAST_AUDIO_REGISTER = 0x5015;
    private static final int NMI_VECTOR = 0xFFFA;
    private static final int PPU_CONTROL = 0x2000;
    private static final int TALL_SPRITES = 0x20;
    private static final int RENDERING = 0x18;

    private static final int PRG_BANK_SIZE = 0x2000;
    private static final int PRG_WINDOWS = 4;
    private static final int PRG_RAM_SIZE = 0x10000;
    private static final int ROM_SELECTED = 0x80;
    private static final int CHR_BANK_SIZE = 0x0400;
    private static final int CHR_WINDOWS = 8;
    private static final int SPRITE_BANKS = 8;
    private static final int BACKGROUND_BANKS = 4;

    private final Mmc5Background background = new Mmc5Background();
    private final Mmc5Audio audio = new Mmc5Audio();

    private final int[] prgBankRegisters = new int[PRG_WINDOWS + 1];
    private final int[] prgOffsets = new int[PRG_WINDOWS];
    private final boolean[] prgWindowIsRam = new boolean[PRG_WINDOWS];
    private int prgMode;
    private int ramProtection1;
    private int ramProtection2;

    private final int[] chrBankRegisters = new int[SPRITE_BANKS + BACKGROUND_BANKS];
    private final int[] spriteOffsets = new int[CHR_WINDOWS];
    private final int[] backgroundOffsets = new int[CHR_WINDOWS];
    private int chrMode;
    private int upperChrBits;
    private boolean backgroundBanksWrittenLast;
    private boolean tallSprites;

    private boolean insidePicture;
    private int scanline;
    private int irqScanline;
    private boolean irqEnabled;
    private boolean irqReached;
    private int factor1;
    private int factor2;

    public Mmc5Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        prgRamData = new byte[PRG_RAM_SIZE];
    }

    @Override
    public void reset() {
        audio.reset();
        background.reset();
        Arrays.fill(prgBankRegisters, 0);
        prgBankRegisters[PRG_WINDOWS] = 0xFF;
        prgMode = 3;
        ramProtection1 = 0;
        ramProtection2 = 0;
        updatePrgWindows();
        Arrays.fill(chrBankRegisters, 0);
        chrMode = 3;
        upperChrBits = 0;
        backgroundBanksWrittenLast = false;
        tallSprites = false;
        updateChrWindows();
        leavePicture();
        irqScanline = 0;
        irqEnabled = false;
        factor1 = 0xFF;
        factor2 = 0xFF;
    }

    @Override
    public byte cpuRead(int address) {
        if (address >= CPU_PRG_ROM_START) {
            return readProgram(address);
        }
        if (address >= CPU_PRG_RAM_START) {
            return prgRamData[ramIndex(prgBankRegisters[0], address)];
        }
        if (address >= EXTENDED_RAM_START) {
            return background.cpuRead(address - EXTENDED_RAM_START);
        }
        return address >= REGISTERS_START ? (byte) readRegister(address) : openBus();
    }

    private byte readProgram(int address) {
        if ((address & ~1) == NMI_VECTOR) {
            leavePicture();
        }
        byte data = programAt(address);
        if ((address >> 13 & 0b11) < PRG_WINDOWS / 2) {
            audio.onProgramRead(data & 0xFF);
        }
        return data;
    }

    private byte programAt(int address) {
        int window = address >> 13 & 0b11;
        int index = prgOffsets[window] + (address & (PRG_BANK_SIZE - 1));
        return prgWindowIsRam[window] ? prgRamData[index] : prgRomData[index];
    }

    /** The chip watches the reads of the program: some end the picture and others play samples. */
    @Override
    public byte peek(int address) {
        return address >= CPU_PRG_ROM_START ? programAt(address) : super.peek(address);
    }

    private int readRegister(int address) {
        return switch (address) {
            case 0x5204 -> readIrqStatus();
            case 0x5205 -> factor1 * factor2;
            case 0x5206 -> factor1 * factor2 >> 8;
            default -> address <= LAST_AUDIO_REGISTER ? audio.read(address - REGISTERS_START) : 0;
        };
    }

    private int readIrqStatus() {
        int status = (irqReached ? 0x80 : 0) | (insidePicture ? 0x40 : 0);
        irqReached = false;
        return status;
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (address >= CPU_PRG_ROM_START) {
            int window = address >> 13 & 0b11;
            if (prgWindowIsRam[window]) {
                writeRam(prgOffsets[window] + (address & (PRG_BANK_SIZE - 1)), data);
            }
        } else if (address >= CPU_PRG_RAM_START) {
            writeRam(ramIndex(prgBankRegisters[0], address), data);
        } else if (address >= EXTENDED_RAM_START) {
            background.cpuWrite(address - EXTENDED_RAM_START, data, insidePicture);
        } else if (address >= REGISTERS_START) {
            writeRegister(address, data & 0xFF);
        }
    }

    /**
     * Writing needs a different key in each of the two protection registers, so that a crash cannot erase a saved game.
     */
    private void writeRam(int index, byte data) {
        if (ramProtection1 == 0b10 && ramProtection2 == 0b01) {
            prgRamData[index] = data;
        }
    }

    private static int ramIndex(int bank, int address) {
        return bank * PRG_BANK_SIZE % PRG_RAM_SIZE + (address & (PRG_BANK_SIZE - 1));
    }

    private void writeRegister(int address, int value) {
        if (address <= LAST_AUDIO_REGISTER) {
            audio.write(address - REGISTERS_START, value);
            return;
        }
        if (address >= 0x5113 && address <= 0x5117) {
            prgBankRegisters[address - 0x5113] = value;
            updatePrgWindows();
            return;
        }
        if (address >= 0x5120 && address <= 0x512B) {
            chrBankRegisters[address - 0x5120] = upperChrBits << 8 | value;
            backgroundBanksWrittenLast = address - 0x5120 >= SPRITE_BANKS;
            updateChrWindows();
            return;
        }
        switch (address) {
            case 0x5100 -> {
                prgMode = value & 0b11;
                updatePrgWindows();
            }
            case 0x5101 -> {
                chrMode = value & 0b11;
                updateChrWindows();
            }
            case 0x5102 -> ramProtection1 = value & 0b11;
            case 0x5103 -> ramProtection2 = value & 0b11;
            case 0x5130 -> {
                upperChrBits = value & 0b11;
                background.setUpperPatternBits(upperChrBits);
            }
            case 0x5203 -> irqScanline = value;
            case 0x5204 -> irqEnabled = (value & 0x80) != 0;
            case 0x5205 -> factor1 = value;
            case 0x5206 -> factor2 = value;
            default -> background.writeRegister(address, value);
        }
    }

    /**
     * Mode 0 has one bank of 32 KB, mode 1 two of 16 KB, mode 2 one of 16 KB and two of 8 KB, and mode 3 four of 8 KB.
     * Larger banks take the lowest bits of their number from the address.
     */
    private void updatePrgWindows() {
        for (int window = 0; window < PRG_WINDOWS; window++) {
            int size = switch (prgMode) {
                case 0 -> 4;
                case 1 -> 2;
                case 2 -> window < 2 ? 2 : 1;
                default -> 1;
            };
            int register = window | size - 1;
            int value = prgBankRegisters[register + 1];
            int bank = value & 0x7F & -size | window & size - 1;
            prgWindowIsRam[window] = register < PRG_WINDOWS - 1 && (value & ROM_SELECTED) == 0;
            prgOffsets[window] = bank * PRG_BANK_SIZE % (prgWindowIsRam[window] ? PRG_RAM_SIZE : prgRomData.length);
        }
    }

    /**
     * The mode is the size of the banks, from 8 KB down to 1 KB. Each bank is set by the last register that it covers.
     */
    private void updateChrWindows() {
        int size = CHR_WINDOWS >> chrMode;
        for (int window = 0; window < CHR_WINDOWS; window++) {
            int register = window | size - 1;
            int offsetInBank = window & size - 1;
            spriteOffsets[window] = chrOffset(chrBankRegisters[register] * size + offsetInBank);
            int backgroundRegister = SPRITE_BANKS + register % BACKGROUND_BANKS;
            backgroundOffsets[window] = chrOffset(chrBankRegisters[backgroundRegister] * size + offsetInBank);
        }
    }

    private int chrOffset(int bank) {
        return bank * CHR_BANK_SIZE % chrData.length;
    }

    @Override
    public byte ppuRead(int address) {
        return chrData[patternIndex(address)];
    }

    @Override
    public void ppuWrite(int address, byte data) {
        if (isChrRam) {
            chrData[patternIndex(address)] = data;
        }
    }

    private int patternIndex(int address) {
        if (background.replacesPatterns()) {
            return background.patternIndex(address) % chrData.length;
        }
        int[] offsets = usesBackgroundBanks() ? backgroundOffsets : spriteOffsets;
        return offsets[address >> 10] + (address & (CHR_BANK_SIZE - 1));
    }

    /**
     * The second set of banks only exists for games with tall sprites. When the CPU uses the bus, the last set that was
     * written answers.
     */
    private boolean usesBackgroundBanks() {
        return tallSprites && switch (background.phase()) {
            case BACKGROUND_FETCHES -> true;
            case SPRITE_FETCHES -> false;
            default -> backgroundBanksWrittenLast;
        };
    }

    @Override
    public byte readNametable(int address, byte[] vram) {
        return background.readNametable(address, vram);
    }

    @Override
    public void writeNametable(int address, byte data, byte[] vram) {
        background.writeNametable(address, data, vram);
    }

    @Override
    public void onPpuRegisterWrite(int address, int value) {
        if (address == PPU_CONTROL) {
            tallSprites = (value & TALL_SPRITES) != 0;
        } else if ((value & RENDERING) == 0) {
            leavePicture();
        }
    }

    @Override
    public void onPpuPhase(PpuPhase phase) {
        switch (phase) {
            case SCANLINE_START -> startScanline();
            case BACKGROUND_FETCHES -> background.startLine(insidePicture ? scanline + 1 : 0);
            case SPRITE_FETCHES -> background.stopLine(phase);
            case PICTURE_END -> leavePicture();
        }
    }

    private void startScanline() {
        if (!insidePicture) {
            insidePicture = true;
            scanline = 0;
            irqReached = false;
            return;
        }
        scanline++;
        irqReached |= scanline == irqScanline;
    }

    private void leavePicture() {
        insidePicture = false;
        irqReached = false;
        background.stopLine(PpuPhase.PICTURE_END);
    }

    @Override
    public void clock() {
        audio.clock();
    }

    @Override
    public double audioLevel() {
        return audio.level();
    }

    @Override
    public boolean irqPending() {
        return irqEnabled && irqReached || audio.irqPending();
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        background.sync(state);
        audio.sync(state);
        state.sync(prgBankRegisters);
        state.sync(prgOffsets);
        state.sync(prgWindowIsRam);
        prgMode = state.sync(prgMode);
        ramProtection1 = state.sync(ramProtection1);
        ramProtection2 = state.sync(ramProtection2);
        state.sync(chrBankRegisters);
        state.sync(spriteOffsets);
        state.sync(backgroundOffsets);
        chrMode = state.sync(chrMode);
        upperChrBits = state.sync(upperChrBits);
        backgroundBanksWrittenLast = state.sync(backgroundBanksWrittenLast);
        tallSprites = state.sync(tallSprites);
        insidePicture = state.sync(insidePicture);
        scanline = state.sync(scanline);
        irqScanline = state.sync(irqScanline);
        irqEnabled = state.sync(irqEnabled);
        irqReached = state.sync(irqReached);
        factor1 = state.sync(factor1);
        factor2 = state.sync(factor2);
    }
}
