package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class NintendoMappersTest {

    private static final int PRG_UNITS = 8;
    private static final int CHR_UNITS = 16;
    private static final int MMC3_BANK_SELECT = 0x8000;
    private static final int MMC3_BANK_DATA = 0x8001;

    @TempDir
    Path directory;

    private Mapper load(int number) throws IOException {
        return InesImage.load(directory, PRG_UNITS, CHR_UNITS, (number & 0x0F) << 4, number & 0xF0).getMapper();
    }

    private static int[] programBanks(Mapper mapper) {
        return new int[]{mapper.cpuRead(0x8000), mapper.cpuRead(0xA000), mapper.cpuRead(0xC000), mapper.cpuRead(0xE000)};
    }

    private static void setBank(Mapper mapper, int register, int bank) {
        mapper.cpuWrite(MMC3_BANK_SELECT, (byte) register);
        mapper.cpuWrite(MMC3_BANK_DATA, (byte) bank);
    }

    @Test
    @DisplayName("MMC2 switches 8 KB of program and MMC4 switches 16 KB")
    void programLayouts() throws IOException {
        Mapper mmc2 = load(9);
        mmc2.cpuWrite(0xA000, (byte) 5);
        assertArrayEquals(new int[]{5, 13, 14, 15}, programBanks(mmc2));

        Mapper mmc4 = load(10);
        mmc4.cpuWrite(0xA000, (byte) 5);
        assertArrayEquals(new int[]{10, 11, 14, 15}, programBanks(mmc4));
    }

    @Test
    @DisplayName("fetching tile $FD or $FE changes the pattern bank after the fetch, for that table only")
    void tileLatch() throws IOException {
        Mapper mapper = load(9);
        mapper.cpuWrite(0xB000, (byte) 1);
        mapper.cpuWrite(0xC000, (byte) 2);
        mapper.cpuWrite(0xE000, (byte) 3);
        assertEquals(8, mapper.ppuRead(0x0000));

        assertEquals(8 + 3, mapper.ppuRead(0x0FD8));
        assertEquals(4, mapper.ppuRead(0x0000));
        assertEquals(12, mapper.ppuRead(0x1000));

        mapper.ppuRead(0x0FE8);
        assertEquals(8, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("in the first table MMC2 reacts to one row of the tile and MMC4 to all of them")
    void latchRows() throws IOException {
        for (int number : new int[]{9, 10}) {
            Mapper mapper = load(number);
            mapper.cpuWrite(0xB000, (byte) 1);
            mapper.cpuWrite(0xC000, (byte) 2);
            mapper.ppuRead(0x0FDB);
            assertEquals(number == 9 ? 8 : 4, mapper.ppuRead(0x0000), "mapper " + number);
        }
    }

    @Test
    @DisplayName("TxSROM chooses the VRAM bank of each nametable with the top bit of the pattern banks")
    void separateNametables() throws IOException {
        Mapper mapper = load(118);
        setBank(mapper, 0, 0x80);
        setBank(mapper, 1, 0x00);
        assertArrayEquals(new int[]{1, 1, 0, 0}, nametables(mapper));

        mapper.cpuWrite(MMC3_BANK_SELECT, (byte) 0x80);
        setBank(mapper, 0x82, 0x00);
        setBank(mapper, 0x83, 0x80);
        setBank(mapper, 0x84, 0x80);
        setBank(mapper, 0x85, 0x00);
        assertArrayEquals(new int[]{0, 1, 1, 0}, nametables(mapper));
    }

    private static int[] nametables(Mapper mapper) {
        return new int[]{mapper.nametableBank(0), mapper.nametableBank(1), mapper.nametableBank(2), mapper.nametableBank(3)};
    }

    @Test
    @DisplayName("TQROM writes to its pattern RAM and leaves the pattern ROM alone")
    void patternRomAndRam() throws IOException {
        Mapper mapper = load(119);
        setBank(mapper, 2, 0x43);
        setBank(mapper, 3, 0x03);
        mapper.ppuWrite(0x1000, (byte) 0x77);
        mapper.ppuWrite(0x1400, (byte) 0x77);

        assertEquals(0x77, mapper.ppuRead(0x1000));
        assertEquals(3, mapper.ppuRead(0x1400));
    }

    @Test
    @DisplayName("DxROM has the bank registers of the MMC3 with a fixed layout")
    void dxRomBanks() throws IOException {
        Mapper mapper = load(206);
        setBank(mapper, 0, 5);
        setBank(mapper, 5, 9);
        setBank(mapper, 6, 3);
        setBank(mapper, 0x80 | 0x40 | 7, 4);

        assertArrayEquals(new int[]{3, 4, 14, 15}, programBanks(mapper));
        assertEquals(4, mapper.ppuRead(0x0000));
        assertEquals(5, mapper.ppuRead(0x0400));
        assertEquals(9, mapper.ppuRead(0x1C00));
    }
}
