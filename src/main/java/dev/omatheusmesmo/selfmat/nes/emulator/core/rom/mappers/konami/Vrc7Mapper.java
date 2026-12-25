package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 85: the VRC7, used by Lagrange Point, which has its FM sound, and by Tiny Toon Adventures 2. The two boards
 * choose the second register of each pair with different address lines, and here both work.
 */
final class Vrc7Mapper extends BankedMapper {

    private static final int SECOND_REGISTER = 0x18;
    private static final int SOUND_REGISTERS = 0x9;
    private static final int SOUND_LINES = 0x30;
    private static final int SOUND_ADDRESS = 0x10;
    private static final int SOUND_DATA = 0x30;
    private static final int SOUND_RESET = 0x40;
    private static final int RAM_ENABLED = 0x80;
    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };

    private final VrcIrq irq = new VrcIrq();
    private final Vrc7Audio audio = new Vrc7Audio();
    private boolean ramEnabled;

    Vrc7Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        irq.reset();
        audio.reset();
        ramEnabled = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int block = address >> 12;
        int second = (address & SECOND_REGISTER) != 0 ? 1 : 0;
        switch (block) {
            case 0x8 -> mapPrg(second, 1, value & 0x3F);
            case SOUND_REGISTERS -> {
                switch (address & SOUND_LINES) {
                    case SOUND_ADDRESS -> audio.setAddress(value);
                    case SOUND_DATA -> audio.write(value);
                    default -> mapPrg(2, 1, value & 0x3F);
                }
            }
            case 0xE -> {
                if (second == 1) {
                    irq.setLatch(value);
                } else {
                    setMirroringMode(MIRRORING[value & 0b11]);
                    ramEnabled = (value & RAM_ENABLED) != 0;
                    audio.setHeldInReset((value & SOUND_RESET) != 0);
                }
            }
            case 0xF -> {
                if (second == 1) {
                    irq.acknowledge();
                } else {
                    irq.writeControl(value);
                }
            }
            default -> mapChr((block - 0xA) * 2 + second, 1, value);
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
    public void clock() {
        irq.clock();
        audio.clock();
    }

    @Override
    public double audioLevel() {
        return audio.level();
    }

    @Override
    public boolean irqPending() {
        return irq.pending();
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        irq.sync(state);
        audio.sync(state);
        ramEnabled = state.sync(ramEnabled);
    }
}
