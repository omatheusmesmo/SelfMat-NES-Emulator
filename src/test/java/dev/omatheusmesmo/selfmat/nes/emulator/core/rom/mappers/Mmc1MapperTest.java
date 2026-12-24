package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Mmc1MapperTest {

    private static final int MMC1_FLAGS = 0x10;
    private static final int CONTROL = 0x8000;
    private static final int CHR_BANK_0 = 0xA000;
    private static final int CHR_BANK_1 = 0xC000;
    private static final int PRG_BANK = 0xE000;

    @TempDir
    Path directory;

    private Mapper mapper;

    @BeforeEach
    void loadCartridge() throws IOException {
        mapper = InesImage.load(directory, 8, 4, MMC1_FLAGS, 0).getMapper();
    }

    private void serialWrite(int register, int value) {
        for (int bit = 0; bit < 5; bit++) {
            mapper.cpuWrite(register, (byte) ((value >> bit) & 1));
        }
    }

    @Test
    @DisplayName("at power-on the first 16 KB bank is at $8000 and the last one is fixed at $C000")
    void powerOnBanks() {
        assertEquals(0, mapper.cpuRead(0x8000));
        assertEquals(14, mapper.cpuRead(0xC000));
        assertEquals(15, mapper.cpuRead(0xFFFF));
    }

    @Test
    @DisplayName("five serial writes switch the 16 KB bank at $8000")
    void switchesPrgBank() {
        serialWrite(PRG_BANK, 3);

        assertEquals(6, mapper.cpuRead(0x8000));
        assertEquals(14, mapper.cpuRead(0xC000));
    }

    @Test
    @DisplayName("a write with bit 7 set discards a half-finished serial load")
    void resetBitDiscardsPartialLoad() {
        mapper.cpuWrite(PRG_BANK, (byte) 1);
        mapper.cpuWrite(PRG_BANK, (byte) 1);
        mapper.cpuWrite(PRG_BANK, (byte) 0x80);

        serialWrite(PRG_BANK, 2);

        assertEquals(4, mapper.cpuRead(0x8000));
    }

    @Test
    @DisplayName("the control register selects 4 KB CHR banks and the mirroring")
    void controlRegister() {
        serialWrite(CONTROL, 0b1_11_10);
        serialWrite(CHR_BANK_0, 3);
        serialWrite(CHR_BANK_1, 5);

        assertEquals(MirroringMode.VERTICAL, mapper.getMirroringMode());
        assertEquals(12, mapper.ppuRead(0x0000));
        assertEquals(20, mapper.ppuRead(0x1000));
    }
}
