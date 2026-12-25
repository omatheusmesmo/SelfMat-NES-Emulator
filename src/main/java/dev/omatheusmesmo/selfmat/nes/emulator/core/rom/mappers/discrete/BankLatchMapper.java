package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Base of the boards built from discrete logic chips. They have a single register: any write to
 * $8000-$FFFF stores a byte that selects banks, and each board wires its bits differently.
 */
abstract class BankLatchMapper extends Mapper {

    private static final int PRG_SLOT_SIZE = 16 * 1024;
    private static final int PRG_RAM_SIZE = 8 * 1024;
    private static final int UPPER_SLOT_START = 0xC000;

    private int lowerPrgOffset;
    private int upperPrgOffset;
    private int chrOffset;

    BankLatchMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        this.prgRamData = new byte[PRG_RAM_SIZE];
    }

    /**
     * Applies the bank selection of this board.
     * @param value The byte written, from 0 to 255.
     */
    abstract void selectBanks(int value);

    @Override
    public void reset() {
        selectPrg32k(0);
        selectChr8k(0);
        selectBanks(0);
    }

    @Override
    public final byte cpuRead(int address) {
        if (address >= UPPER_SLOT_START) {
            return prgRomData[(upperPrgOffset + address - UPPER_SLOT_START) % prgRomData.length];
        }
        if (address >= CPU_PRG_ROM_START) {
            return prgRomData[(lowerPrgOffset + address - CPU_PRG_ROM_START) % prgRomData.length];
        }
        return address >= CPU_PRG_RAM_START ? prgRamData[address - CPU_PRG_RAM_START] : 0;
    }

    @Override
    public final void cpuWrite(int address, byte data) {
        if (address >= CPU_PRG_ROM_START) {
            selectBanks(data & 0xFF);
        } else if (address >= CPU_PRG_RAM_START) {
            prgRamData[address - CPU_PRG_RAM_START] = data;
        }
    }

    @Override
    public final byte ppuRead(int address) {
        return chrData[(chrOffset + address) % chrData.length];
    }

    @Override
    public final void ppuWrite(int address, byte data) {
        if (isChrRam) {
            chrData[(chrOffset + address) % chrData.length] = data;
        }
    }

    final void selectPrg32k(int bank) {
        lowerPrgOffset = bank * 2 * PRG_SLOT_SIZE;
        upperPrgOffset = lowerPrgOffset + PRG_SLOT_SIZE;
    }

    /**
     * Switches the 16 KB at $8000 and keeps the last bank of the ROM at $C000.
     */
    final void selectPrg16kWithFixedLast(int bank) {
        lowerPrgOffset = bank * PRG_SLOT_SIZE;
        upperPrgOffset = prgRomData.length - PRG_SLOT_SIZE;
    }

    final void selectChr8k(int bank) {
        chrOffset = bank * CHR_BANK_SIZE_BYTES;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        lowerPrgOffset = state.sync(lowerPrgOffset);
        upperPrgOffset = state.sync(upperPrgOffset);
        chrOffset = state.sync(chrOffset);
    }
}
