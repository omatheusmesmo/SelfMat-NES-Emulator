package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RomLoaderTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("the mapper number joins the high nibbles of flags 6 (low part) and flags 7 (high part)")
    void mapperNumberIsDecoded() throws IOException {
        assertEquals(1, InesImage.load(directory, 2, 1, 0x10, 0x00).NESFileHeader().getMapperNumber());
        assertEquals(4, InesImage.load(directory, 2, 1, 0x40, 0x00).NESFileHeader().getMapperNumber());
        assertEquals(66, InesImage.load(directory, 2, 1, 0x20, 0x40).NESFileHeader().getMapperNumber());
        assertThrows(UnsupportedOperationException.class, () -> InesImage.load(directory, 2, 1, 0x20, 0xF0));
    }

    @Test
    @DisplayName("flags 6 bit 0 selects vertical mirroring and bit 3 four-screen VRAM")
    void mirroringIsDecoded() throws IOException {
        assertEquals(MirroringMode.HORIZONTAL, InesImage.load(directory, 1, 1, 0x00, 0).getMapper().getMirroringMode());
        assertEquals(MirroringMode.VERTICAL, InesImage.load(directory, 1, 1, 0x01, 0).getMapper().getMirroringMode());
        assertEquals(MirroringMode.FOUR_SCREEN, InesImage.load(directory, 1, 1, 0x08, 0).getMapper().getMirroringMode());
    }

    @Test
    @DisplayName("flags 6 bit 1 is the battery and bit 2 the trainer")
    void batteryAndTrainerAreDecoded() throws IOException {
        NESFileHeader battery = InesImage.load(directory, 1, 1, 0x02, 0).NESFileHeader();
        assertTrue(battery.usesBattery());
        assertFalse(battery.hasTrainer());

        ICartridge trained = InesImage.load(directory, 1, 1, 0x04, 0);
        assertTrue(trained.NESFileHeader().hasTrainer());
        assertFalse(trained.NESFileHeader().usesBattery());
        assertEquals((byte) 0xEE, trained.trainerData()[511]);
        assertEquals(0, trained.cpuRead(0x8000));
    }

    @Test
    @DisplayName("a cartridge with no CHR ROM gets writable CHR RAM")
    void chrRamIsWritable() throws IOException {
        ICartridge cartridge = InesImage.load(directory, 1, 0, 0, 0);

        cartridge.getMapper().ppuWrite(0x1234, (byte) 0x5A);

        assertEquals((byte) 0x5A, cartridge.getMapper().ppuRead(0x1234));
    }

    @Test
    @DisplayName("CHR ROM ignores writes")
    void chrRomIsReadOnly() throws IOException {
        ICartridge cartridge = InesImage.load(directory, 1, 1, 0, 0);

        cartridge.getMapper().ppuWrite(0x0400, (byte) 0x5A);

        assertEquals(1, cartridge.getMapper().ppuRead(0x0400));
    }

    @Test
    @DisplayName("bank counts above 127 are unsigned")
    void bankCountsAreUnsigned() throws IOException {
        NESFileHeader header = InesImage.load(directory, 128, 128, 0x40, 0).NESFileHeader();

        assertEquals(2048, header.getPrgRomSize());
        assertEquals(1024, header.getChrRomSize());
    }

    @Test
    @DisplayName("a truncated file is rejected instead of being padded")
    void truncatedFileIsRejected() throws IOException {
        byte[] image = InesImage.build(1, 1, 0, 0);
        Path file = Files.write(directory.resolve("short.nes"), java.util.Arrays.copyOf(image, image.length - 1));

        assertThrows(IOException.class, () -> new RomLoader().loadRom(file.toString()));
    }

    @Test
    @DisplayName("NES 2.0 headers carry larger numbers and the version of the console")
    void readsNes2() {
        NESFileHeader header = header(0x20, 0x01, 0x50, 0x18, 0x03, 0x21, 0, 0, 1);

        assertEquals(0x315, header.getMapperNumber());
        assertEquals(0x120 * 16, header.getPrgRomSize());
        assertEquals(0x201 * 8, header.getChrRomSize());
        assertEquals(Optional.of(Region.PAL), header.getRegion());
        assertEquals(Optional.of(Region.DENDY), header(1, 1, 0, 8, 0, 0, 0, 0, 3).getRegion());
        assertEquals(3 * 1024, header(20 << 2 | 1, 1, 0, 8, 0, 0x0F, 0, 0, 0).getPrgRomSize());
        assertThrows(IllegalArgumentException.class, () -> header(0xFF, 1, 0, 8, 0, 0x0F, 0, 0, 0).getPrgRomSize());
    }

    @Test
    @DisplayName("the name that old tools left in the header is not part of the mapper number")
    void ignoresTextInTheHeader() {
        assertEquals(4, header(8, 8, 0x40, 'D', 'i', 's', 'k', 'D', 'u', 'd', 'e', '!').getMapperNumber());
        assertEquals(Optional.empty(), header(8, 8, 0x40, 0).getRegion());
        assertEquals(Optional.of(Region.PAL), header(8, 8, 0x40, 0, 0, 1).getRegion());
    }

    /** @param values The bytes after the signature. The missing ones are zero. */
    private static NESFileHeader header(int... values) {
        List<Byte> bytes = new ArrayList<>(List.of((byte) 'N', (byte) 'E', (byte) 'S', (byte) 0x1A));
        for (int i = 0; i < 12; i++) {
            bytes.add(i < values.length ? (byte) values[i] : 0);
        }
        return new NESFileHeader(bytes);
    }
}
