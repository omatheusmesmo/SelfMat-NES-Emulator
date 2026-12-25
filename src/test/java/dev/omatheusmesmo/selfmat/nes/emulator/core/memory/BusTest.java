package dev.omatheusmesmo.selfmat.nes.emulator.core.memory;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuBus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.NESFileHeader;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.NRomMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BusTest {

    private Bus bus;
    private Ppu ppu;
    private MockCartridge mockCartridge;

    // Manual mock for ICartridge to avoid Mockito issues with records
    static class MockCartridge implements ICartridge {
        private byte lastCpuReadValue = 0x00;
        private int lastCpuReadAddress = 0x0000;
        private byte lastCpuWriteValue = 0x00;
        private int lastCpuWriteAddress = 0x0000;
        private final Mapper chrRam = new NRomMapper(0, 16 * 1024, 0, false);

        @Override
        public byte cpuRead(int address) {
            this.lastCpuReadAddress = address;
            return lastCpuReadValue;
        }

        @Override
        public void cpuWrite(int address, byte data) {
            this.lastCpuWriteAddress = address;
            this.lastCpuWriteValue = data;
        }

        @Override
        public Mapper getMapper() { return chrRam; }

        @Override
        public void loadMapperData(byte[] prgRomData, byte[] chrRomData) { /* Not needed for Bus tests */ }

        // Implementations for ICartridge methods not directly used by Bus tests
        @Override
        public NESFileHeader NESFileHeader() { return null; }
        @Override
        public byte[] prgRomData() { return null; }
        @Override
        public byte[] chrRomData() { return null; }
        @Override
        public byte[] trainerData() { return null; }

        public void setCpuReadValue(byte value) {
            this.lastCpuReadValue = value;
        }

        public int getLastCpuReadAddress() {
            return lastCpuReadAddress;
        }

        public byte getLastCpuWriteValue() {
            return lastCpuWriteValue;
        }

        public int getLastCpuWriteAddress() {
            return lastCpuWriteAddress;
        }
    }


    @BeforeEach
    void setUp() {
        mockCartridge = new MockCartridge();
        bus = new Bus(mockCartridge);
    }

    // --- RAM Tests ---

    @Test
    @DisplayName("Should write and read byte from CPU RAM correctly")
    void shouldWriteAndReadByteFromCpuRamCorrectly() {
        final int address = 0x0010;
        final byte expectedValue = (byte) 0xAB;
        bus.write(address, expectedValue);
        assertEquals(expectedValue, bus.read(address));
    }

    @Test
    @DisplayName("Should handle CPU RAM mirroring correctly")
    void shouldHandleCpuRamMirroringCorrectly() {
        final int originalAddress = 0x0050;
        final int mirroredAddress1 = 0x0850; // original + 0x800
        final int mirroredAddress2 = 0x1050; // original + 0x1000
        final int mirroredAddress3 = 0x1850; // original + 0x1800
        final byte expectedValue = (byte) 0xCD;

        // Write to original address
        bus.write(originalAddress, expectedValue);

        // Read from mirrored addresses
        assertEquals(expectedValue, bus.read(mirroredAddress1));
        assertEquals(expectedValue, bus.read(mirroredAddress2));
        assertEquals(expectedValue, bus.read(mirroredAddress3));

        // Write to a mirrored address and check original
        final byte newValue = (byte) 0xEF;
        bus.write(mirroredAddress1, newValue);
        assertEquals(newValue, bus.read(originalAddress));
    }

    // --- PPU Registers Tests ---

    @Test
    @DisplayName("Should reach the PPU registers through any mirror in $2000-$3FFF")
    void shouldRoutePpuRegistersWithMirroring() {
        ppu = new Ppu(new PpuBus(mockCartridge));
        bus = new Bus(mockCartridge, ppu, new Controller(), new Controller());
        writeVramAddress(0x2005, 0x2006);
        bus.write(0x2007, (byte) 0x56);
        letPpuRun();

        writeVramAddress(0x2005, 0x3FFE);
        bus.read(0x3FFF);
        letPpuRun();

        assertEquals((byte) 0x56, bus.read(0x200F));
    }

    private void writeVramAddress(int vramAddress, int register) {
        bus.write(register, (byte) (vramAddress >> 8));
        bus.write(register, (byte) vramAddress);
        letPpuRun();
    }

    private void letPpuRun() {
        for (int i = 0; i < 6; i++) {
            ppu.clock();
        }
    }

    // --- APU/IO Registers Tests ---

    @Test
    @DisplayName("Should route the APU registers and leave the write-only ones as open bus")
    void shouldRouteApuRegisters() {
        bus.write(0x4015, (byte) 0x01);
        bus.write(0x4003, (byte) 0x08);

        assertEquals(0x01, bus.read(0x4015));
        assertEquals(0x08, bus.read(0x4003), "the last value on the bus");
    }

    @Test
    @DisplayName("Should copy a whole CPU page to sprite memory on an OAM DMA and stall the CPU")
    void shouldRunOamDma() {
        for (int i = 0; i < 256; i++) {
            bus.write(0x0200 + i, (byte) (i & 0xE3));
        }

        bus.write(0x4014, (byte) 0x02);

        assertEquals(514, runDma(), "513 cycles plus one to align, because the write was in a put cycle");
        for (int i = 0; i < 256; i++) {
            bus.write(0x2003, (byte) i);
            assertEquals((byte) (i & 0xE3), bus.read(0x2004));
        }
    }

    private int runDma() {
        int cycles = 0;
        do {
            bus.clock(0);
            cycles++;
        } while (bus.runsDma(0x0000));
        return cycles - 1;
    }

    private void writeStrobe(int value) {
        bus.write(0x4016, (byte) value);
        bus.clock(0);
        bus.clock(0);
    }

    @Test
    @DisplayName("Should strobe both controllers through $4016 and read each one from its own port")
    void shouldRouteControllers() {
        Controller controller1 = new Controller();
        Controller controller2 = new Controller();
        bus = new Bus(mockCartridge, new Ppu(new PpuBus(mockCartridge)), controller1, controller2);
        controller1.setPressed(Button.A, true);
        controller2.setPressed(Button.B, true);

        writeStrobe(1);
        writeStrobe(0);

        bus.write(0x0000, (byte) 0x40);
        assertEquals(0x41, bus.read(0x4016), "the upper bits are what was on the bus");
        assertEquals(0x40, bus.read(0x4016));
        assertEquals(0x40, bus.read(0x4017));
        assertEquals(0x41, bus.read(0x4017));
    }

    @Test
    @DisplayName("A controller takes reads in consecutive cycles as a single one")
    void shouldClockControllerOncePerRunOfReads() {
        Controller controller1 = new Controller();
        bus = new Bus(mockCartridge, new Ppu(new PpuBus(mockCartridge)), controller1, new Controller());
        controller1.setPressed(Button.A, true);
        writeStrobe(1);
        writeStrobe(0);

        assertEquals(1, bus.read(0x4016) & 1);
        bus.clock(0);
        assertEquals(1, bus.read(0x4016) & 1);
        bus.clock(0);
        bus.clock(0);
        assertEquals(0, bus.read(0x4016) & 1);
    }

    @Test
    @DisplayName("Reading the APU status does not reach the bus outside the CPU chip")
    void shouldKeepStatusInsideTheChip() {
        bus.write(0x4015, (byte) 0x01);
        bus.write(0x4003, (byte) 0x08);
        bus.write(0x0000, (byte) 0x72);

        assertEquals(0x21, bus.read(0x4015), "bit 5 is what was on the bus");
        assertEquals(0x72, bus.read(0x4000));
    }

    // --- Cartridge Delegation Tests ---

    @Test
    @DisplayName("Should delegate CPU read to Cartridge for cartridge space")
    void shouldDelegateCpuReadToCartridge() {
        final int cartridgeReadAddress = 0x8000;
        final byte expectedReadValue = (byte) 0xCC;
        mockCartridge.setCpuReadValue(expectedReadValue); // Set mock to return this value

        assertEquals(expectedReadValue, bus.read(cartridgeReadAddress));
    }

    @Test
    @DisplayName("Should delegate CPU write to Cartridge for cartridge space")
    void shouldDelegateCpuWriteToCartridge() {
        final int cartridgeWriteAddress = 0xC000;
        final byte dataToWrite = (byte) 0xDD;
        bus.write(cartridgeWriteAddress, dataToWrite);

        assertEquals(dataToWrite, mockCartridge.getLastCpuWriteValue());
        assertEquals(cartridgeWriteAddress, mockCartridge.getLastCpuWriteAddress());
    }

    // --- Boundary Condition Tests ---

    @Test
    @DisplayName("Should correctly handle reads/writes at RAM boundary addresses (0x0000 and 0x1FFF)")
    void shouldHandleRamBoundaryAddresses() {
        final int lowerRamAddress = 0x0000;
        final int upperRamAddress = 0x1FFF;
        final byte lowerValue = (byte) 0x11;
        final byte upperValue = (byte) 0x22;

        bus.write(lowerRamAddress, lowerValue);
        bus.write(upperRamAddress, upperValue);

        assertEquals(lowerValue, bus.read(lowerRamAddress));
        assertEquals(upperValue, bus.read(upperRamAddress));
    }

    @Test
    @DisplayName("Should not throw on PPU/APU/IO boundary addresses (0x2000, 0x3FFF, 0x4000, 0x401F)")
    void shouldHandlePpuAndIoBoundaryAddresses() {
        final int ppuLowerAddress = 0x2000;
        final int ppuUpperAddress = 0x3FFF;
        final int ioLowerAddress = 0x4000;
        final int ioUpperAddress = 0x401F;

        assertDoesNotThrow(() -> {
            bus.write(ppuLowerAddress, (byte) 0x01);
            bus.read(ppuLowerAddress);

            bus.write(ppuUpperAddress, (byte) 0x02);
            bus.read(ppuUpperAddress);

            bus.write(ioLowerAddress, (byte) 0x03);
            bus.read(ioLowerAddress);

            bus.write(ioUpperAddress, (byte) 0x04);
            bus.read(ioUpperAddress);
        });
    }

    @Test
    @DisplayName("Should delegate CPU access correctly at cartridge boundary addresses (0x4020 and 0xFFFF)")
    void shouldHandleCartridgeBoundaryAddresses() {
        final int firstCartridgeAddress = 0x4020;
        final int lastCartridgeAddress = 0xFFFF;

        final byte expectedReadValue = (byte) 0xAB;
        mockCartridge.setCpuReadValue(expectedReadValue);

        assertEquals(expectedReadValue, bus.read(firstCartridgeAddress));
        assertEquals(firstCartridgeAddress, mockCartridge.getLastCpuReadAddress());

        assertEquals(expectedReadValue, bus.read(lastCartridgeAddress));
        assertEquals(lastCartridgeAddress, mockCartridge.getLastCpuReadAddress());

        final byte firstWriteValue = (byte) 0xCD;
        final byte lastWriteValue = (byte) 0xEF;

        bus.write(firstCartridgeAddress, firstWriteValue);
        assertEquals(firstWriteValue, mockCartridge.getLastCpuWriteValue());
        assertEquals(firstCartridgeAddress, mockCartridge.getLastCpuWriteAddress());

        bus.write(lastCartridgeAddress, lastWriteValue);
        assertEquals(lastWriteValue, mockCartridge.getLastCpuWriteValue());
        assertEquals(lastCartridgeAddress, mockCartridge.getLastCpuWriteAddress());
    }
}
