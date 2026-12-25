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

class CamericaMapperTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("the bank register is in the upper half and Fire Hawk's nametable register at $9000")
    void registers() throws IOException {
        Mapper mapper = InesImage.load(directory, 8, 0, 0x71, 0x40).getMapper();

        mapper.cpuWrite(0x8000, (byte) 5);
        assertEquals(0, mapper.cpuRead(0x8000));
        assertEquals(MirroringMode.VERTICAL, mapper.getMirroringMode());

        mapper.cpuWrite(0xC000, (byte) 5);
        assertEquals(10, mapper.cpuRead(0x8000));
        assertEquals(14, mapper.cpuRead(0xC000));

        mapper.cpuWrite(0x9000, (byte) 0x10);
        assertEquals(MirroringMode.SINGLE_SCREEN_UPPER, mapper.getMirroringMode());
    }
}
