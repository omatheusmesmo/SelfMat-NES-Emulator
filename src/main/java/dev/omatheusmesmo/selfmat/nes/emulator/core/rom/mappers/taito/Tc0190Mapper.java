package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.taito;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;

/**
 * Mapper 33: the Taito TC0190, used by Don Doko Don. The mirroring is in the register of the first program bank.
 */
final class Tc0190Mapper extends BankedMapper {

    private static final int REGISTERS_END = 0xBFFF;
    private static final int HORIZONTAL = 0x40;

    Tc0190Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        if (address > REGISTERS_END) {
            return;
        }
        switch (address & 0xA003) {
            case 0x8000 -> {
                mapPrg(0, 1, value & 0x3F);
                setMirroringMode((value & HORIZONTAL) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
            }
            case 0x8001 -> mapPrg(1, 1, value & 0x3F);
            case 0x8002 -> mapChr(0, 2, value);
            case 0x8003 -> mapChr(2, 2, value);
            default -> mapChr(4 + (address & 0b11), 1, value);
        }
    }
}
