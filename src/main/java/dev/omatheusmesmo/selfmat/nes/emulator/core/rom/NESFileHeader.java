package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;

import java.util.List;
import java.util.Optional;

public class NESFileHeader {
    private static final int PRG_COUNT = 4;
    private static final int CHR_COUNT = 5;
    private static final int FLAGS_6 = 6;
    private static final int FLAGS_7 = 7;
    private static final int MAPPER_BITS = 8;
    private static final int ROM_SIZE_BITS = 9;
    private static final int TV_SYSTEM = 9;
    private static final int PRG_RAM_SIZE = 10;
    private static final int CHR_RAM_SIZE = 11;
    private static final int TIMING = 12;
    private static final int UNUSED_START = 12;
    private static final int DEFAULT_INPUT = 15;
    private static final int ZAPPER_INPUT = 0x08;
    private static final int MAX_SIZE_EXPONENT = 32;
    private static final long MAX_ROM_BYTES = 64L << 20;

    private final List<Byte> header;

    public NESFileHeader(List<Byte> header) {
        this.header = header;
    }

    public boolean isValid() {
        return header.get(0) == (byte) 0x4E && header.get(1) == (byte) 0x45 &&
               header.get(2) == (byte) 0x53 && header.get(3) == (byte) 0x1A;
    }

    /**
     * @return The PRG ROM size in KB.
     */
    public int getPrgRomSize() {
        return isInes2() ? romSize(unsigned(PRG_COUNT), unsigned(ROM_SIZE_BITS) & 0x0F, 16) : unsigned(PRG_COUNT) * 16;
    }

    /**
     * @return The CHR ROM size in KB, or 0 when the cartridge has CHR RAM instead.
     */
    public int getChrRomSize() {
        return isInes2() ? romSize(unsigned(CHR_COUNT), unsigned(ROM_SIZE_BITS) >> 4, 8) : unsigned(CHR_COUNT) * 8;
    }

    /**
     * NES 2.0 adds four bits to each size. When they are all set, the other byte is an exponent and a multiplier.
     */
    private static int romSize(int count, int upperBits, int unitKilobytes) {
        if (upperBits != 0x0F) {
            return (upperBits << 8 | count) * unitKilobytes;
        }
        long bytes = (1L << Math.min(count >> 2, MAX_SIZE_EXPONENT)) * ((count & 0b11) * 2 + 1);
        if (bytes > MAX_ROM_BYTES || bytes % 1024 != 0) {
            throw new IllegalArgumentException("Unsupported ROM size: " + bytes + " bytes");
        }
        return (int) (bytes / 1024);
    }

    /**
     * @return The iNES mapper number: its low nibble is the high nibble of flags 6, its high nibble the one of flags 7,
     * and NES 2.0 adds four more bits. Old tools wrote their name over the end of the header, flags 7 included.
     */
    public int getMapperNumber() {
        int low = unsigned(FLAGS_6) >> 4;
        if (isInes2()) {
            return low | unsigned(FLAGS_7) & 0xF0 | (unsigned(MAPPER_BITS) & 0x0F) << 8;
        }
        return hasTextInTheEnd() ? low : low | unsigned(FLAGS_7) & 0xF0;
    }

    private boolean hasTextInTheEnd() {
        return header.subList(UNUSED_START, header.size()).stream().anyMatch(value -> value != 0);
    }

    /** @return Which of the boards that share the mapper number the cartridge has, or 0 when the header cannot tell. */
    public int getSubmapper() {
        return isInes2() ? unsigned(MAPPER_BITS) >> 4 : 0;
    }

    /** @return The size of the program RAM in bytes, with or without battery, or 0 when the header does not tell it. */
    public int getPrgRamBytes() {
        return ramSize(PRG_RAM_SIZE);
    }

    /** @return The size of the pattern RAM in bytes, with or without battery, or 0 when the header does not tell it. */
    public int getChrRamBytes() {
        return ramSize(CHR_RAM_SIZE);
    }

    /** One half of the byte is the memory without battery, and the other one the memory that has it. */
    private int ramSize(int index) {
        return isInes2() ? shiftedSize(unsigned(index) & 0x0F) + shiftedSize(unsigned(index) >> 4) : 0;
    }

    private static int shiftedSize(int shift) {
        return shift == 0 ? 0 : 64 << shift;
    }

    /**
     * @return The version of the console that the game was made for, when the header is of the kind that tells it.
     */
    public Optional<Region> getRegion() {
        if (isInes2()) {
            return Optional.of(switch (unsigned(TIMING) & 0b11) {
                case 1 -> Region.PAL;
                case 3 -> Region.DENDY;
                default -> Region.NTSC;
            });
        }
        return !hasTextInTheEnd() && unsigned(TV_SYSTEM) == 1 ? Optional.of(Region.PAL) : Optional.empty();
    }

    /** @return Whether the header asks for a light gun in the second port, which only the new kind can do. */
    public boolean usesZapper() {
        return isInes2() && (unsigned(DEFAULT_INPUT) & 0x3F) == ZAPPER_INPUT;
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
