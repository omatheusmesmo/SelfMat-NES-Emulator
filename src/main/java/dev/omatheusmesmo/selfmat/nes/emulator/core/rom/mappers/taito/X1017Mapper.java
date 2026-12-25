package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.taito;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 82: the Taito X1-017, used by SD Keiji: Blader. The registers are at the end of the RAM area, and each part of the
 * 5 KB of RAM needs its own value to be used.
 */
final class X1017Mapper extends BankedMapper {

    private static final int REGISTERS = 0x7EF0;
    private static final int LAST_REGISTER = 0x7EFF;
    private static final int RAM_PART_SIZE = 0x800;
    private static final int[] RAM_KEYS = {0xCA, 0x69, 0x84};
    private static final int INVERTED = 0b10;

    private final int[] chrRegisters = new int[6];
    private final int[] ramControls = new int[RAM_KEYS.length];
    private boolean inverted;

    X1017Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        for (int register = 0; register < chrRegisters.length; register++) {
            chrRegisters[register] = 0;
        }
        for (int part = 0; part < ramControls.length; part++) {
            ramControls[part] = 0;
        }
        inverted = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        throw new IllegalStateException("There are no registers over the ROM");
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (address >= REGISTERS && address <= LAST_REGISTER) {
            select(address - REGISTERS, data & 0xFF);
        } else if (address < CPU_PRG_ROM_START) {
            super.cpuWrite(address, data);
        }
    }

    private void select(int register, int value) {
        switch (register) {
            case 0x0, 0x1, 0x2, 0x3, 0x4, 0x5 -> chrRegisters[register] = value;
            case 0x6 -> {
                setMirroringMode((value & 1) != 0 ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
                inverted = (value & INVERTED) != 0;
            }
            case 0x7, 0x8, 0x9 -> ramControls[register - 0x7] = value;
            case 0xA, 0xB, 0xC -> mapPrg(register - 0xA, 1, value >> 2 & 0x0F);
            default -> { }
        }
        mapPatterns();
    }

    private void mapPatterns() {
        int half = CHR_WINDOWS / 2;
        int large = inverted ? half : 0;
        mapChr(large, 2, chrRegisters[0] >> 1);
        mapChr(large + 2, 2, chrRegisters[1] >> 1);
        for (int window = 0; window < half; window++) {
            mapChr(half - large + window, 1, chrRegisters[2 + window]);
        }
    }

    private boolean isRamEnabled(int offset) {
        int part = offset / RAM_PART_SIZE;
        return part < RAM_KEYS.length && ramControls[part] == RAM_KEYS[part];
    }

    @Override
    protected byte readPrgRam(int offset) {
        return isRamEnabled(offset) ? super.readPrgRam(offset) : (byte) (CPU_PRG_RAM_START + offset >> 8);
    }

    @Override
    protected void writePrgRam(int offset, byte data) {
        if (isRamEnabled(offset)) {
            super.writePrgRam(offset, data);
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(chrRegisters);
        state.sync(ramControls);
        inverted = state.sync(inverted);
    }
}
