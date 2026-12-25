package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 206: the simpler chip that came before the MMC3. It has the same bank registers, but no IRQ, no choice of
 * layout, and mirroring fixed by the board.
 */
public class DxRomMapper extends BankedMapper {

    private static final int FIRST_REGISTERS_END = 0x9FFF;

    private int selectedRegister;

    public DxRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        selectedRegister = 0;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        if (address > FIRST_REGISTERS_END) {
            return;
        }
        if ((address & 1) == 0) {
            selectedRegister = value & 0b111;
        } else {
            selectBank(value);
        }
    }

    private void selectBank(int value) {
        switch (selectedRegister) {
            case 0, 1 -> mapChr(selectedRegister * 2, 2, (value & 0x3F) >> 1);
            case 6, 7 -> mapPrg(selectedRegister - 6, 1, value & 0x0F);
            default -> mapChr(selectedRegister + 2, 1, value & 0x3F);
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        selectedRegister = state.sync(selectedRegister);
    }
}
