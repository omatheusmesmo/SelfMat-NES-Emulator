package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;

/**
 * A board whose only register is one byte that selects everything. The boards of this kind only differ in the place of
 * the register and in the meaning of its bits, so each one is a {@link Wiring}.
 */
final class LatchBoard extends BankedMapper {

    /** Where the games write the register. */
    enum Place {
        /** Over the ROM, at $8000-$FFFF. */
        ROM(0x8000, 0x8000),
        /** Instead of the RAM, at $6000-$7FFF. */
        RAM(0xE000, 0x6000),
        /** At $6000-$6FFF. The other half did nothing useful for the emulator: it made speech. */
        LOWER_RAM(0xF000, 0x6000),
        /** At $4100-$5FFF, in the odd pages. */
        EXPANSION(0xE100, 0x4100);

        private final int mask;
        private final int match;

        Place(int mask, int match) {
            this.mask = mask;
            this.match = match;
        }

        private boolean answers(int address) {
            return (address & mask) == match;
        }
    }

    /** What a board does with the byte. */
    @FunctionalInterface
    interface Wiring {
        void select(LatchBoard board, int value);
    }

    private final Place place;
    private final Wiring wiring;

    private LatchBoard(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring,
                       Place place, Wiring wiring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        this.place = place;
        this.wiring = wiring;
    }

    static MapperFamily.Board of(Place place, Wiring wiring) {
        return (number, prgSize, chrSize, vertical) -> new LatchBoard(number, prgSize, chrSize, vertical, place, wiring);
    }

    @Override
    public void reset() {
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
        wiring.select(this, 0);
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (place.answers(address)) {
            wiring.select(this, data & 0xFF);
        } else if (address < CPU_PRG_ROM_START) {
            super.cpuWrite(address, data);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        throw new IllegalStateException("The register is written before it gets here");
    }

    /** Switches all the program memory. */
    void prg32k(int bank) {
        mapPrg(0, PRG_WINDOWS, bank);
    }

    /** Switches the 16 KB at $8000. */
    void lowerPrg(int bank) {
        mapPrg(0, 2, bank);
    }

    /** Switches the 16 KB at $C000. */
    void upperPrg(int bank) {
        mapPrg(2, 2, bank);
    }

    void chr8k(int bank) {
        mapChr(0, CHR_WINDOWS, bank);
    }

    void lowerChr(int bank) {
        mapChr(0, CHR_WINDOWS / 2, bank);
    }

    void upperChr(int bank) {
        mapChr(CHR_WINDOWS / 2, CHR_WINDOWS / 2, bank);
    }

    void singleScreen(boolean upper) {
        setMirroringMode(upper ? MirroringMode.SINGLE_SCREEN_UPPER : MirroringMode.SINGLE_SCREEN_LOWER);
    }

    void mirroring(MirroringMode mode) {
        setMirroringMode(mode);
    }
}
