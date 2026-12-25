package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;

/**
 * The NINA-001 board of Mapper 34, used by Impossible Mission II. Its registers are the last three bytes of the RAM,
 * which keeps what is written to them.
 */
final class Nina001Mapper extends BankedMapper {

    private static final int PRG_REGISTER = 0x7FFD;
    private static final int LOWER_CHR_REGISTER = 0x7FFE;
    private static final int UPPER_CHR_REGISTER = 0x7FFF;

    Nina001Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        mapPrg(0, PRG_WINDOWS, 0);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    public void cpuWrite(int address, byte data) {
        super.cpuWrite(address, data);
        switch (address) {
            case PRG_REGISTER -> mapPrg(0, PRG_WINDOWS, data & 1);
            case LOWER_CHR_REGISTER -> mapChr(0, CHR_WINDOWS / 2, data & 0x0F);
            case UPPER_CHR_REGISTER -> mapChr(CHR_WINDOWS / 2, CHR_WINDOWS / 2, data & 0x0F);
            default -> { }
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
    }
}
