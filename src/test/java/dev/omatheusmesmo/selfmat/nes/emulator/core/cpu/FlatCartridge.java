package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.NESFileHeader;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

/**
 * Test double that exposes a flat 64 KB memory as the cartridge side of the CPU bus.
 * Used to place the reset and interrupt vectors without loading a real ROM.
 */
final class FlatCartridge implements ICartridge {

    private static final int ADDRESS_SPACE = 0x10000;
    private static final int BYTE_MASK = 0xFF;

    private final byte[] memory = new byte[ADDRESS_SPACE];

    void setVector(int vectorAddress, int target) {
        memory[vectorAddress] = (byte) (target & BYTE_MASK);
        memory[vectorAddress + 1] = (byte) ((target >> 8) & BYTE_MASK);
    }

    @Override
    public byte cpuRead(int address) {
        return memory[address];
    }

    @Override
    public void cpuWrite(int address, byte data) {
        memory[address] = data;
    }

    @Override
    public NESFileHeader NESFileHeader() { return null; }

    @Override
    public byte[] prgRomData() { return null; }

    @Override
    public byte[] chrRomData() { return null; }

    @Override
    public byte[] trainerData() { return null; }

    @Override
    public Mapper getMapper() { return null; }

    @Override
    public void loadMapperData(byte[] prgRomData, byte[] chrRomData) { }
}
