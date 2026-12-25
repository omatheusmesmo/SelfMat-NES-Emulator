package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo.DxRomMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 95: the chip of DxROM with a bit of its two large pattern banks wired to the nametables. Used by Dragon Buster.
 */
final class PatternNametablesMapper extends DxRomMapper {

    private static final int NAMETABLE = 0x20;
    private static final int FIRST_PRG_REGISTER = 6;

    private final int[] nametables = new int[2];

    PatternNametablesMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        super.reset();
        nametables[0] = 0;
        nametables[1] = 0;
    }

    @Override
    protected void selectBank(int register, int value) {
        if (register < nametables.length) {
            nametables[register] = (value & NAMETABLE) != 0 ? 1 : 0;
        }
        super.selectBank(register, register < FIRST_PRG_REGISTER ? value & ~NAMETABLE : value);
    }

    @Override
    public int nametableBank(int table) {
        return nametables[table >> 1];
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(nametables);
    }
}
