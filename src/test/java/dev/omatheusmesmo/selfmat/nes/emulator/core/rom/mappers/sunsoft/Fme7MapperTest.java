package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Fme7MapperTest {

    @TempDir
    Path directory;

    private Mapper mapper;

    @BeforeEach
    void loadCartridge() throws IOException {
        mapper = InesImage.load(directory, 8, 16, 0x50, 0x40).getMapper();
    }

    private void command(int number, int value) {
        mapper.cpuWrite(0x8000, (byte) number);
        mapper.cpuWrite(0xA000, (byte) value);
    }

    @Test
    @DisplayName("the window at $6000 shows ROM, RAM or nothing")
    void lowWindow() {
        command(0x8, 5);
        assertEquals(5, mapper.cpuRead(0x6000));

        command(0x8, 0xC0);
        mapper.cpuWrite(0x6000, (byte) 0x77);
        assertEquals(0x77, mapper.cpuRead(0x6000));

        command(0x8, 0x40);
        mapper.cpuWrite(0x6000, (byte) 0x11);
        assertEquals(0x60, mapper.cpuRead(0x6000));

        command(0x8, 0xC0);
        assertEquals(0x77, mapper.cpuRead(0x6000));
    }

    @Test
    @DisplayName("the counter asks for an interrupt when it passes zero, and any control write acknowledges it")
    void interrupt() {
        command(0xE, 2);
        command(0xF, 0);
        command(0xD, 0x81);

        mapper.clock();
        mapper.clock();
        assertFalse(mapper.irqPending());
        mapper.clock();
        assertTrue(mapper.irqPending());

        command(0xD, 0x81);
        assertFalse(mapper.irqPending());
    }
}
