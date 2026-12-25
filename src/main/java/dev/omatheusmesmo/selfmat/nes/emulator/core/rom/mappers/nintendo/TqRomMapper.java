package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MMC3Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 119: an MMC3 with both pattern ROM and pattern RAM. One bit of the bank number chooses between them.
 */
public class TqRomMapper extends MMC3Mapper {

    private static final int RAM_BANK = 0x40;
    private static final int BANK_SIZE = 0x0400;

    private final byte[] chrRam = new byte[CHR_BANK_SIZE_BYTES];

    public TqRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public byte ppuRead(int address) {
        return usesRam(address) ? chrRam[ramIndex(address)] : super.ppuRead(address);
    }

    @Override
    public void ppuWrite(int address, byte data) {
        if (usesRam(address)) {
            chrRam[ramIndex(address)] = data;
        }
    }

    private boolean usesRam(int address) {
        return (chrBank(address >> 10) & RAM_BANK) != 0;
    }

    private int ramIndex(int address) {
        return (chrBank(address >> 10) * BANK_SIZE | address & (BANK_SIZE - 1)) % chrRam.length;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(chrRam);
    }
}
