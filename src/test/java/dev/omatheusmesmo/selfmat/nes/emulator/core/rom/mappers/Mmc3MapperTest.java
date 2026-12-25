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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Mmc3MapperTest {

    private static final int MMC3_FLAGS = 0x40;
    private static final int FOUR_SCREEN_FLAG = 0x08;
    private static final int LAST_8K_BANK = 15;

    @TempDir
    Path directory;

    private Mapper mapper;
    private long dot;

    @BeforeEach
    void loadCartridge() throws IOException {
        mapper = InesImage.load(directory, 8, 32, MMC3_FLAGS, 0).getMapper();
    }

    private void setBank(int select, int bank) {
        mapper.cpuWrite(0x8000, (byte) select);
        mapper.cpuWrite(0x8001, (byte) bank);
    }

    private void startIrq(int latch) {
        mapper.cpuWrite(0xC000, (byte) latch);
        mapper.cpuWrite(0xC001, (byte) 0);
        mapper.cpuWrite(0xE001, (byte) 0);
    }

    private void scanline() {
        mapper.onPpuAddress(0x0000, dot);
        mapper.onPpuAddress(0x1000, dot + 260);
        dot += 341;
    }

    private int scanlinesUntilIrq() {
        int scanlines = 0;
        while (!mapper.irqPending()) {
            scanline();
            scanlines++;
        }
        return scanlines;
    }

    @Test
    @DisplayName("the last two 8 KB banks are fixed at $C000 and $E000")
    void fixedBanks() {
        assertEquals(LAST_8K_BANK - 1, mapper.cpuRead(0xC000));
        assertEquals(LAST_8K_BANK, mapper.cpuRead(0xE000));
    }

    @Test
    @DisplayName("changing the PRG mode bit remaps immediately, without waiting for a bank data write")
    void prgModeAppliesOnBankSelect() {
        setBank(6, 3);
        assertEquals(3, mapper.cpuRead(0x8000));

        mapper.cpuWrite(0x8000, (byte) 0x46);

        assertEquals(LAST_8K_BANK - 1, mapper.cpuRead(0x8000));
        assertEquals(3, mapper.cpuRead(0xC000));
    }

    @Test
    @DisplayName("PRG bank numbers past the end of the ROM wrap around")
    void prgBankWraps() {
        setBank(6, 0x13);

        assertEquals(3, mapper.cpuRead(0x8000));
    }

    @Test
    @DisplayName("CHR bank numbers above 127 are unsigned")
    void chrBankIsUnsigned() {
        setBank(2, 200);

        assertEquals((byte) 200, mapper.ppuRead(0x1000));
    }

    @Test
    @DisplayName("the IRQ fires latch + 1 scanlines after a reload")
    void irqFiresAfterLatchPlusOne() {
        startIrq(5);

        assertEquals(6, scanlinesUntilIrq());
    }

    @Test
    @DisplayName("latch values above 127 are unsigned")
    void irqLatchIsUnsigned() {
        startIrq(200);

        assertEquals(201, scanlinesUntilIrq());
    }

    @Test
    @DisplayName("after reaching zero the counter reloads by itself, giving a periodic IRQ")
    void irqCounterReloadsByItself() {
        startIrq(5);
        scanlinesUntilIrq();
        mapper.cpuWrite(0xE000, (byte) 0);
        assertFalse(mapper.irqPending());
        mapper.cpuWrite(0xE001, (byte) 0);

        assertEquals(6, scanlinesUntilIrq());
    }

    @Test
    @DisplayName("short dips of the address line, as between two tile fetches, are not counted")
    void shortDipsAreFiltered() {
        startIrq(1);
        scanline();

        for (int i = 0; i < 50; i++) {
            mapper.onPpuAddress(0x2000, dot);
            mapper.onPpuAddress(0x1000, dot + 4);
            dot += 8;
        }
        assertFalse(mapper.irqPending());

        scanline();
        assertTrue(mapper.irqPending());
    }

    @Test
    @DisplayName("a disabled IRQ counts but never asserts the line")
    void disabledIrqStaysLow() {
        startIrq(1);
        mapper.cpuWrite(0xE000, (byte) 0);

        for (int i = 0; i < 10; i++) {
            scanline();
        }

        assertFalse(mapper.irqPending());
    }

    @Test
    @DisplayName("four-screen cartridges ignore the mirroring register")
    void fourScreenIsHardwired() throws IOException {
        mapper.cpuWrite(0xA000, (byte) 1);
        assertEquals(MirroringMode.HORIZONTAL, mapper.getMirroringMode());

        Mapper fourScreen = InesImage.load(directory, 8, 32, MMC3_FLAGS | FOUR_SCREEN_FLAG, 0).getMapper();
        fourScreen.cpuWrite(0xA000, (byte) 1);

        assertTrue(fourScreen.getMirroringMode() == MirroringMode.FOUR_SCREEN);
    }
}
