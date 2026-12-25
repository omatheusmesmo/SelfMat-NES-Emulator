package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.taito;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mappers 80 and 207: the Taito X1-005, used by Kyonshiizu 2 and Fudou Myouou Den. The registers are at the end of the RAM
 * area, and the chip has its own 128 bytes of memory. In the second board, the pattern banks choose the nametables.
 */
final class X1005Mapper extends BankedMapper {

    private static final int NAMETABLE_BOARD = 207;
    private static final int REGISTERS = 0x7EF0;
    private static final int REGISTERS_MASK = 0xFF70;
    private static final int RAM_START = 0x7F00;
    private static final int RAM_SIZE = 128;
    private static final int RAM_KEY = 0xA3;
    private static final int NAMETABLE = 0x80;

    private final int[] nametables = new int[2];
    private boolean ramEnabled;

    X1005Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        prgRamData = new byte[RAM_SIZE];
    }

    @Override
    public void reset() {
        nametables[0] = 0;
        nametables[1] = 0;
        ramEnabled = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        throw new IllegalStateException("There are no registers over the ROM");
    }

    @Override
    public byte cpuRead(int address) {
        if (address >= CPU_PRG_ROM_START) {
            return super.cpuRead(address);
        }
        return address >= RAM_START && ramEnabled ? prgRamData[address % RAM_SIZE] : (byte) (address >> 8);
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (address >= CPU_PRG_ROM_START) {
            return;
        }
        if (address >= RAM_START) {
            if (ramEnabled) {
                prgRamData[address % RAM_SIZE] = data;
            }
        } else if ((address & REGISTERS_MASK) == (REGISTERS & REGISTERS_MASK)) {
            select(address & 0x0F, data & 0xFF);
        }
    }

    private void select(int register, int value) {
        switch (register) {
            case 0x0, 0x1 -> {
                nametables[register] = value / NAMETABLE;
                mapChr(register * 2, 2, (mapperNumber == NAMETABLE_BOARD ? value % NAMETABLE : value) >> 1);
            }
            case 0x2, 0x3, 0x4, 0x5 -> mapChr(register + 2, 1, value);
            case 0x6, 0x7 -> setMirroringMode((value & 1) != 0 ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
            case 0x8, 0x9 -> ramEnabled = value == RAM_KEY;
            default -> mapPrg((register - 0xA) / 2, 1, value & 0x3F);
        }
    }

    @Override
    public int nametableBank(int table) {
        return mapperNumber == NAMETABLE_BOARD ? nametables[table >> 1] : super.nametableBank(table);
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(nametables);
        ramEnabled = state.sync(ramEnabled);
    }
}
