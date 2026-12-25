package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Loads each board through its iNES number, so the factories and the header decoding are covered as well.
 * PRG bytes hold their 8 KB bank number and CHR bytes their 1 KB bank number.
 */
class DiscreteMappersTest {

    private static final int PRG_128K = 8;
    private static final int CHR_128K = 16;

    @TempDir
    Path directory;

    private Mapper load(int number, int chrUnits) throws IOException {
        return InesImage.load(directory, PRG_128K, chrUnits, (number & 0x0F) << 4, number & 0xF0).getMapper();
    }

    private static void assertPrg(Mapper mapper, int bankAt8000, int bankAtC000) {
        assertEquals(bankAt8000, mapper.cpuRead(0x8000));
        assertEquals(bankAt8000 + 1, mapper.cpuRead(0xBFFF));
        assertEquals(bankAtC000, mapper.cpuRead(0xC000));
        assertEquals(bankAtC000 + 1, mapper.cpuRead(0xFFFF));
    }

    @Test
    @DisplayName("UxROM switches $8000, keeps the last bank at $C000 and has CHR RAM")
    void uxRom() throws IOException {
        Mapper mapper = load(2, 0);
        assertPrg(mapper, 0, 14);

        mapper.cpuWrite(0x8000, (byte) 5);
        mapper.ppuWrite(0x1FFF, (byte) 0x77);

        assertPrg(mapper, 10, 14);
        assertEquals(0x77, mapper.ppuRead(0x1FFF));
    }

    @Test
    @DisplayName("CNROM switches only CHR")
    void cnRom() throws IOException {
        Mapper mapper = load(3, CHR_128K);

        mapper.cpuWrite(0xFFFF, (byte) 3);

        assertPrg(mapper, 0, 2);
        assertEquals(24, mapper.ppuRead(0x0000));
        assertEquals(31, mapper.ppuRead(0x1FFF));
    }

    @Test
    @DisplayName("AxROM switches 32 KB and picks the nametable with bit 4")
    void axRom() throws IOException {
        Mapper mapper = load(7, 0);
        assertEquals(MirroringMode.SINGLE_SCREEN_LOWER, mapper.getMirroringMode());

        mapper.cpuWrite(0x8000, (byte) 0x12);

        assertPrg(mapper, 8, 10);
        assertEquals(MirroringMode.SINGLE_SCREEN_UPPER, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("Color Dreams takes PRG from the low bits and CHR from the high nibble")
    void colorDreams() throws IOException {
        Mapper mapper = load(11, CHR_128K);

        mapper.cpuWrite(0x8000, (byte) 0xF1);

        assertPrg(mapper, 4, 6);
        assertEquals(120, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("BNROM switches 32 KB, and the NINA-001 board that shares its number is rejected")
    void bnRom() throws IOException {
        Mapper mapper = load(34, 0);

        mapper.cpuWrite(0x8000, (byte) 3);

        assertPrg(mapper, 12, 14);
        assertThrows(UnsupportedOperationException.class, () -> load(34, 2));
    }

    @Test
    @DisplayName("GxROM takes CHR from the low bits and PRG from bits 4-5")
    void gxRom() throws IOException {
        Mapper mapper = load(66, 4);

        mapper.cpuWrite(0x8000, (byte) 0x21);

        assertPrg(mapper, 8, 10);
        assertEquals(8, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("bank numbers past the end of the ROM wrap around")
    void banksWrap() throws IOException {
        Mapper mapper = load(2, 0);

        mapper.cpuWrite(0x8000, (byte) 0xFB);

        assertPrg(mapper, 6, 14);
    }
}
