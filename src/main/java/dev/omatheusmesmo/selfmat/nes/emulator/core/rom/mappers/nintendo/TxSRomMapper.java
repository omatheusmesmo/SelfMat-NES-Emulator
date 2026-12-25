package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MMC3Mapper;

/**
 * Mapper 118: an MMC3 whose highest pattern bank bit is wired to the VRAM, so each nametable is chosen separately.
 */
public class TxSRomMapper extends MMC3Mapper {

    private static final int VRAM_BANK_SHIFT = 7;

    public TxSRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    /**
     * The PPU puts nametable addresses on the same lines as those of the first pattern table.
     */
    @Override
    public int nametableBank(int table) {
        return chrBank(table) >> VRAM_BANK_SHIFT & 1;
    }
}
