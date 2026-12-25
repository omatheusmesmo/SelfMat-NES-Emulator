package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Builds small synthetic iNES files, so loader and mapper tests need no copyrighted ROM.
 * Every PRG byte holds the number of the 8 KB bank it belongs to, and every CHR byte the number of its
 * 1 KB bank, which makes the bank mapped at an address visible by reading any byte of it.
 */
public final class InesImage {

    private static final int HEADER_SIZE = 16;
    private static final int TRAINER_SIZE = 512;
    private static final int PRG_UNIT = 16 * 1024;
    private static final int CHR_UNIT = 8 * 1024;
    private static final int PRG_MARK_SIZE = 8 * 1024;
    private static final int CHR_MARK_SIZE = 1024;
    private static final int TRAINER_FLAG = 0x04;

    private InesImage() {
    }

    public static byte[] build(int prgUnits, int chrUnits, int flags6, int flags7) {
        int trainerSize = (flags6 & TRAINER_FLAG) != 0 ? TRAINER_SIZE : 0;
        int prgStart = HEADER_SIZE + trainerSize;
        int chrStart = prgStart + prgUnits * PRG_UNIT;
        byte[] image = new byte[chrStart + chrUnits * CHR_UNIT];
        byte[] header = {'N', 'E', 'S', 0x1A, (byte) prgUnits, (byte) chrUnits, (byte) flags6, (byte) flags7};
        System.arraycopy(header, 0, image, 0, header.length);
        Arrays.fill(image, HEADER_SIZE, prgStart, (byte) 0xEE);
        for (int i = prgStart; i < chrStart; i++) {
            image[i] = (byte) ((i - prgStart) / PRG_MARK_SIZE);
        }
        for (int i = chrStart; i < image.length; i++) {
            image[i] = (byte) ((i - chrStart) / CHR_MARK_SIZE);
        }
        return image;
    }

    public static ICartridge load(Path directory, int prgUnits, int chrUnits, int flags6, int flags7) throws IOException {
        Path file = Files.write(directory.resolve("synthetic.nes"), build(prgUnits, chrUnits, flags6, flags7));
        return new RomLoader().loadRom(file.toString());
    }
}
