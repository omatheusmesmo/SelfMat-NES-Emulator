package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.stream.Stream;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.HORIZONTAL;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.SINGLE_SCREEN_LOWER;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.SINGLE_SCREEN_UPPER;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.VERTICAL;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks what each simple board does with a value, against its documented register. The cartridges have 256 KB of
 * program and 128 KB of patterns, all the bits of the value matter, and banks are in units of 8 KB and 1 KB.
 */
class LatchBoardsTest {

    private static final int PRG_UNITS = 16;
    private static final int CHR_UNITS = 16;
    private static final int FOUR_SCREEN = 0x08;

    @TempDir
    Path directory;

    private record Expected(int prgAt8000, int prgAtC000, int chrAt0000, int chrAt1000, MirroringMode mirroring) {
    }

    private record Case(int mapper, int address, int value, Expected expected) {
    }

    @TestFactory
    @DisplayName("each board takes its banks and its mirroring from the documented bits")
    Stream<DynamicTest> registers() {
        return Stream.of(
                new Case(38, 0x7000, 0b1001, new Expected(4, 6, 16, 20, HORIZONTAL)),
                new Case(70, 0x8000, 0x5A, new Expected(10, 30, 80, 84, HORIZONTAL)),
                new Case(72, 0xC000, 0xC5, new Expected(10, 30, 40, 44, HORIZONTAL)),
                new Case(78, 0x8000, 0x3D, new Expected(10, 30, 24, 28, SINGLE_SCREEN_UPPER)),
                new Case(79, 0x4100, 0b1101, new Expected(4, 6, 40, 44, HORIZONTAL)),
                new Case(86, 0x6000, 0x62, new Expected(8, 10, 48, 52, HORIZONTAL)),
                new Case(87, 0x6000, 0b01, new Expected(0, 30, 16, 20, HORIZONTAL)),
                new Case(89, 0x8000, 0xDA, new Expected(10, 30, 80, 84, SINGLE_SCREEN_UPPER)),
                new Case(92, 0x8000, 0xC5, new Expected(0, 10, 40, 44, HORIZONTAL)),
                new Case(93, 0x8000, 0x51, new Expected(10, 30, 0, 4, HORIZONTAL)),
                new Case(94, 0x8000, 0b10100, new Expected(10, 30, 0, 4, HORIZONTAL)),
                new Case(97, 0x8000, 0x85, new Expected(30, 10, 0, 4, VERTICAL)),
                new Case(101, 0x6000, 0b01, new Expected(0, 30, 8, 12, HORIZONTAL)),
                new Case(113, 0x4120, 0xE9, new Expected(20, 22, 72, 76, VERTICAL)),
                new Case(140, 0x6000, 0x2B, new Expected(8, 10, 88, 92, HORIZONTAL)),
                new Case(146, 0x5100, 0b1101, new Expected(4, 6, 40, 44, HORIZONTAL)),
                new Case(152, 0x8000, 0xDA, new Expected(10, 30, 80, 84, SINGLE_SCREEN_UPPER)),
                new Case(180, 0x8000, 5, new Expected(0, 10, 0, 4, HORIZONTAL)),
                new Case(184, 0x6000, 0x23, new Expected(0, 30, 12, 24, HORIZONTAL))
        ).map(board -> DynamicTest.dynamicTest("mapper " + board.mapper(), () -> {
            Mapper mapper = load(board.mapper(), 0);
            mapper.cpuWrite(board.address(), (byte) board.value());
            assertEquals(board.expected(), stateOf(mapper));
        }));
    }

    private Mapper load(int mapper, int flags) throws IOException {
        return InesImage.load(directory, PRG_UNITS, CHR_UNITS, (mapper & 0x0F) << 4 | flags, mapper & 0xF0).getMapper();
    }

    private static Expected stateOf(Mapper mapper) {
        return new Expected(mapper.cpuRead(0x8000), mapper.cpuRead(0xC000), mapper.ppuRead(0x0000), mapper.ppuRead(0x1000),
                mapper.getMirroringMode());
    }

    @Test
    @DisplayName("boards with their register in the expansion area ignore the pages of the console")
    void expansionAddress() throws IOException {
        Mapper mapper = load(79, 0);

        mapper.cpuWrite(0x4200, (byte) 0b1101);
        mapper.cpuWrite(0x8000, (byte) 0b1101);

        assertEquals(0, mapper.cpuRead(0x8000));
        assertEquals(0, mapper.ppuRead(0));
    }

    @Test
    @DisplayName("the boards of Jaleco only take a bank when its bit goes up")
    void risingBit() throws IOException {
        Mapper mapper = load(72, 0);

        mapper.cpuWrite(0x8000, (byte) 0x85);
        mapper.cpuWrite(0x8000, (byte) 0x83);
        assertEquals(10, mapper.cpuRead(0x8000));

        mapper.cpuWrite(0x8000, (byte) 0x03);
        mapper.cpuWrite(0x8000, (byte) 0x83);
        assertEquals(6, mapper.cpuRead(0x8000));
    }

    @Test
    @DisplayName("an old header marks the board of Holy Diver, which changes the direction of the mirroring")
    void holyDiver() throws IOException {
        Mapper mapper = load(78, FOUR_SCREEN);

        mapper.cpuWrite(0x8000, (byte) 0x08);
        assertEquals(VERTICAL, mapper.getMirroringMode());
        mapper.cpuWrite(0x8000, (byte) 0x00);
        assertEquals(HORIZONTAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("the protected CNROM hides its patterns after certain values")
    void protectedCnRom() throws IOException {
        Mapper mapper = load(185, 0);
        assertEquals(0, mapper.ppuRead(0));

        mapper.cpuWrite(0x8000, (byte) 0x13);
        assertEquals((byte) 0xFF, mapper.ppuRead(0));
        mapper.cpuWrite(0x8000, (byte) 0x11);
        assertEquals(0, mapper.ppuRead(0));
    }

    @Test
    @DisplayName("the cartridges with four games keep the bank inside the block of the game")
    void quattro() throws IOException {
        Mapper mapper = load(232, 0);

        mapper.cpuWrite(0x8000, (byte) 0b10000);
        mapper.cpuWrite(0xC000, (byte) 1);

        assertEquals(18, mapper.cpuRead(0x8000));
        assertEquals(22, mapper.cpuRead(0xC000));
    }

    @Test
    @DisplayName("NINA-001 keeps in its RAM what is written to the registers")
    void nina001() throws IOException {
        Mapper mapper = load(34, 0);

        mapper.cpuWrite(0x7FFD, (byte) 1);
        mapper.cpuWrite(0x7FFE, (byte) 3);
        mapper.cpuWrite(0x7FFF, (byte) 5);

        assertEquals(new Expected(4, 6, 12, 20, HORIZONTAL), stateOf(mapper));
        assertEquals(5, mapper.cpuRead(0x7FFF));
    }

    @Test
    @DisplayName("UNROM 512 has 32 KB of pattern RAM and one nametable, chosen by the game, when the header says so")
    void unrom512() throws IOException {
        Mapper mapper = InesImage.load(directory, PRG_UNITS, 0, 0xE0 | FOUR_SCREEN, 0x10).getMapper();
        mapper.ppuWrite(0, (byte) 1);
        assertEquals(SINGLE_SCREEN_LOWER, mapper.getMirroringMode());

        mapper.cpuWrite(0x8000, (byte) 0xE5);
        mapper.ppuWrite(0, (byte) 4);

        assertEquals(new Expected(10, 30, 4, 0, SINGLE_SCREEN_UPPER), stateOf(mapper));
        mapper.cpuWrite(0x8000, (byte) 0);
        assertEquals(1, mapper.ppuRead(0));
    }
}
