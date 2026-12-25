package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mappers 24 and 26: the VRC6, used by Akumajou Densetsu, the Japanese Castlevania III. The two boards differ in the
 * order of the two register lines.
 */
public class Vrc6Mapper extends BankedMapper {

    private static final int SWAPPED_LINES = 26;
    private static final MirroringMode[] MIRRORING = {
            MirroringMode.VERTICAL, MirroringMode.HORIZONTAL, MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER
    };

    private final VrcIrq irq = new VrcIrq();
    private final Vrc6Audio audio = new Vrc6Audio();

    public Vrc6Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        irq.reset();
        audio.reset();
        mapPrg(0, 2, 0);
        mapPrg(2, 1, 0);
        mapPrg(3, 1, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int register = register(address);
        switch (address >> 12) {
            case 0x8 -> mapPrg(0, 2, value & 0x0F);
            case 0x9, 0xA -> audio.write(address >> 12, register, value);
            case 0xB -> {
                if (register == 3) {
                    setMirroringMode(MIRRORING[value >> 2 & 0b11]);
                } else {
                    audio.write(0xB, register, value);
                }
            }
            case 0xC -> mapPrg(2, 1, value & 0x1F);
            case 0xD -> mapChr(register, 1, value);
            case 0xE -> mapChr(4 + register, 1, value);
            case 0xF -> writeIrq(register, value);
            default -> { }
        }
    }

    private int register(int address) {
        int lines = address & 0b11;
        return mapperNumber == SWAPPED_LINES ? (lines & 1) << 1 | lines >> 1 : lines;
    }

    private void writeIrq(int register, int value) {
        switch (register) {
            case 0 -> irq.setLatch(value);
            case 1 -> irq.writeControl(value);
            case 2 -> irq.acknowledge();
            default -> { }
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
    }
}
