package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 68: the Sunsoft-4, used by After Burner. It can show banks of the pattern ROM as nametables, which gives the game
 * large backgrounds without writing them.
 */
final class Sunsoft4Mapper extends BankedMapper {

    private static final int ROM_NAMETABLES = 0x10;
    private static final int RAM_ENABLED = 0x10;
    private static final int UPPER_HALF = 0x80;
    private static final int NAMETABLE_SIZE = 0x400;
    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };

    private final int[] nametableBanks = new int[2];
    private boolean romNametables;
    private boolean ramEnabled;

    Sunsoft4Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        nametableBanks[0] = UPPER_HALF;
        nametableBanks[1] = UPPER_HALF;
        romNametables = false;
        ramEnabled = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int register = address >> 12;
        switch (register) {
            case 0x8, 0x9, 0xA, 0xB -> mapChr((register & 0b11) * 2, 2, value);
            case 0xC, 0xD -> nametableBanks[register & 1] = UPPER_HALF | value;
            case 0xE -> {
                setMirroringMode(MIRRORING[value & 0b11]);
                romNametables = (value & ROM_NAMETABLES) != 0;
            }
            default -> {
                mapPrg(0, 2, value & 0x0F);
                ramEnabled = (value & RAM_ENABLED) != 0;
            }
        }
    }

    @Override
    public byte readNametable(int address, byte[] vram) {
        if (!romNametables) {
            return super.readNametable(address, vram);
        }
        int bank = nametableBanks[nametableBank(address / NAMETABLE_SIZE) & 1];
        return chrData[(bank * NAMETABLE_SIZE + address % NAMETABLE_SIZE) % chrData.length];
    }

    @Override
    public void writeNametable(int address, byte data, byte[] vram) {
        if (!romNametables) {
            super.writeNametable(address, data, vram);
        }
    }

    @Override
    protected byte readPrgRam(int offset) {
        return ramEnabled ? super.readPrgRam(offset) : (byte) (CPU_PRG_RAM_START + offset >> 8);
    }

    @Override
    protected void writePrgRam(int offset, byte data) {
        if (ramEnabled) {
            super.writePrgRam(offset, data);
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(nametableBanks);
        romNametables = state.sync(romNametables);
        ramEnabled = state.sync(ramEnabled);
    }
}
