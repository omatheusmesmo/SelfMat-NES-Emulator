package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import java.util.List;

public class NESFileHeader {
    private static final int PRG_COUNT = 4;
    private static final int CHR_COUNT = 5;
    private static final int FLAGS_6 = 6;
    private static final int FLAGS_7 = 7;

    private final List<Byte> header;

    public NESFileHeader(List<Byte> header) {
        this.header = header;
    }

    public boolean isValid() {
        return header.get(0) == (byte) 0x4E && header.get(1) == (byte) 0x45 &&
               header.get(2) == (byte) 0x53 && header.get(3) == (byte) 0x1A;
    }

    public int getPrgRomSize() {
        return unsigned(PRG_COUNT) * 16; // Size in KB
    }

    /**
     * @return The CHR ROM size in KB, or 0 when the cartridge has CHR RAM instead.
     */
    public int getChrRomSize() {
        return unsigned(CHR_COUNT) * 8;
    }

    /**
     * @return The iNES mapper number: its low nibble is the high nibble of flags 6, its high nibble the one of flags 7.
     */
    public int getMapperNumber() {
        return (unsigned(FLAGS_6) >> 4) | (unsigned(FLAGS_7) & 0xF0);
    }

    public boolean isVerticalMirroring() {
        return (unsigned(FLAGS_6) & 0x01) != 0;
    }

    public boolean usesBattery() {
        return (unsigned(FLAGS_6) & 0x02) != 0;
    }

    public boolean hasTrainer() {
        return (unsigned(FLAGS_6) & 0x04) != 0;
    }

    public boolean hasFourScreenVram() {
        return (unsigned(FLAGS_6) & 0x08) != 0;
    }

    public boolean isInes2() {
        return (unsigned(FLAGS_7) & 0x0C) == 0x08;
    }

    private int unsigned(int index) {
        return header.get(index) & 0xFF;
    }
}
