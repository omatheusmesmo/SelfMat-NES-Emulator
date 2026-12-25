package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 75: the VRC1, the first of the chips of Konami, used by Ganbare Goemon. The highest bit of its two pattern banks
 * is in the register of the mirroring.
 */
final class Vrc1Mapper extends BankedMapper {

    private final int[] chrBanks4k = new int[2];

    Vrc1Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        chrBanks4k[0] = 0;
        chrBanks4k[1] = 0;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address >> 12) {
            case 0x8 -> mapPrg(0, 1, value & 0x0F);
            case 0xA -> mapPrg(1, 1, value & 0x0F);
            case 0xC -> mapPrg(2, 1, value & 0x0F);
            case 0x9 -> {
                setMirroringMode((value & 1) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
                chrBanks4k[0] = chrBanks4k[0] & 0x0F | (value & 0b010) << 3;
                chrBanks4k[1] = chrBanks4k[1] & 0x0F | (value & 0b100) << 2;
            }
            case 0xE -> chrBanks4k[0] = chrBanks4k[0] & 0x10 | value & 0x0F;
            case 0xF -> chrBanks4k[1] = chrBanks4k[1] & 0x10 | value & 0x0F;
            default -> { }
        }
        mapChr(0, CHR_WINDOWS / 2, chrBanks4k[0]);
        mapChr(CHR_WINDOWS / 2, CHR_WINDOWS / 2, chrBanks4k[1]);
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(chrBanks4k);
    }
}
