package dev.omatheusmesmo.selfmat.nes.emulator.core.memory;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cheat.CheatDevice;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Zapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuBus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The Bus connects all components of the NES (CPU, RAM, PPU, APU, Cartridge).
 * It handles the memory mapping logic.
 */
public class Bus {

    // --- Constants for Memory Mapping ---
    private static final int RAM_START_ADDRESS = 0x0000;
    private static final int RAM_END_ADDRESS = 0x1FFF; // 2KB RAM mirrored 4 times
    private static final int RAM_SIZE = 2048; // 2KB
    private static final int RAM_MIRROR_MASK = 0x07FF; // Mask to extract lowest 11 bits, mapping mirrored addresses to 2KB RAM
    private static final int ADDRESS_MASK_16BIT = 0xFFFF;
    private static final int ADDRESS_HIGH_BITS_MASK = 0xF000; // Mask to get the highest 4 bits (for switch cases)
    private static final int BLOCK_4KB_SIZE = 0x1000; // 4KB block size for switch cases

    private static final int PPU_REGISTERS_START = 0x2000;
    private static final int PPU_REGISTERS_END = 0x3FFF; // 8 PPU registers mirrored every 8 bytes
    private static final int PPU_REGISTERS_MIRROR_MASK = 0x0007; // Mask to extract lowest 3 bits, mirroring 8 PPU registers across 0x2000-0x3FFF range

    private static final int APU_IO_START_ADDRESS = 0x4000;
    private static final int APU_IO_END_ADDRESS = 0x401F;
    private static final int APU_OAM_DMA_ADDRESS = 0x4014;
    private static final int OAM_DMA_LENGTH = 256;
    private static final int OAM_DMA_STALL_CYCLES = 513;
    private static final int PPU_OAM_DATA_REGISTER = 4;
    private static final int APU_STATUS_ADDRESS = 0x4015;
    private static final int APU_CONTROLLER_1_ADDRESS = 0x4016;
    private static final int APU_CONTROLLER_2_ADDRESS = 0x4017;

    private static final int DMC_FETCH_STALL_CYCLES = 4;
    /** Value of the data bus bits that no device drives in this range: the high byte of the address just fetched. */
    private static final int PPU_MASK_REGISTER = 0x2001;
    private static final byte IO_OPEN_BUS = 0x40;

    private static final int CARTRIDGE_MEMORY_START = 0x6000;
    private static final int CARTRIDGE_END_ADDRESS = 0xFFFF; // End of CPU address space (0xFFFF)

    private final byte[] cpuRam = new byte[RAM_SIZE];
    private final ICartridge cartridge; // Now uses the interface
    private final Ppu ppu;
    private final Apu apu;
    private final Controller controller1;
    private final Controller controller2;

    private int stallCycles;
    private CheatDevice cheats;
    private Zapper zapper;

    /**
     * Creates a bus with its own freshly powered-on devices, for uses that only need the CPU side of the machine.
     */
    public Bus(ICartridge cartridge) {
        this(cartridge, new Ppu(new PpuBus(cartridge)), new Controller(), new Controller());
    }

    public Bus(ICartridge cartridge, Ppu ppu, Controller controller1, Controller controller2) {
        this(cartridge, ppu, controller1, controller2, new Apu.Timing(Region.NTSC));
    }

    public Bus(ICartridge cartridge, Ppu ppu, Controller controller1, Controller controller2, Apu.Timing timing) {
        this.apu = new Apu(this::fetchDmcSample, timing);
        this.cartridge = java.util.Objects.requireNonNull(cartridge, "Cartridge cannot be null");
        this.ppu = java.util.Objects.requireNonNull(ppu, "PPU cannot be null");
        this.controller1 = java.util.Objects.requireNonNull(controller1, "Controller 1 cannot be null");
        this.controller2 = java.util.Objects.requireNonNull(controller2, "Controller 2 cannot be null");
    }

    /**
     * Returns and clears the CPU cycles that DMA transfers have taken from the CPU since the last call.
     */
    public int takeStallCycles() {
        int cycles = stallCycles;
        stallCycles = 0;
        return cycles;
    }

    /** @return The APU, which lives here because its DMC channel reads samples through the bus. */
    public Apu apu() {
        return apu;
    }

    private int fetchDmcSample(int address) {
        stallCycles += DMC_FETCH_STALL_CYCLES;
        return read(address);
    }

    /**
     * Copies a 256-byte page of CPU memory into the PPU sprite memory, halting the CPU meanwhile.
     */
    private void runOamDma(int page) {
        for (int offset = 0; offset < OAM_DMA_LENGTH; offset++) {
            ppu.writeRegister(PPU_OAM_DATA_REGISTER, read(page * OAM_DMA_LENGTH + offset));
        }
        stallCycles += OAM_DMA_STALL_CYCLES + (apu.onOddCycle() ? 0 : 1);
    }

    /**
     * Reads a byte from the bus at the specified 16-bit address.
     */
    public byte read(int address) {
        address &= ADDRESS_MASK_16BIT; // Ensure 16-bit address
        byte value = readDevice(address);
        return cheats == null ? value : cheats.read(address, value);
    }

    private byte readDevice(int address) {
        // Use a switch on the high bits of the address for block routing
        // This is a common way to simplify memory mapping logic.
        // The cases are based on 4KB blocks (0x1000) for finer grain.
        switch (address & ADDRESS_HIGH_BITS_MASK) { // Check the highest 4 bits (e.g., 0x0000, 0x1000, 0x2000, etc.)
            case RAM_START_ADDRESS: // 0x0000 - 0x0FFF: CPU RAM and its mirror
            case RAM_START_ADDRESS + BLOCK_4KB_SIZE: // 0x1000 - 0x1FFF: CPU RAM mirror
                return cpuRam[address & RAM_MIRROR_MASK];
            case PPU_REGISTERS_START: // 0x2000 - 0x2FFF: PPU registers and its mirror
            case PPU_REGISTERS_START + BLOCK_4KB_SIZE: // 0x3000 - 0x3FFF: PPU mirror
                // Need to normalize to 0x2000-0x2007 for PPU logic, then apply mirror mask
                int ppuReadIndex = (address - PPU_REGISTERS_START) & PPU_REGISTERS_MIRROR_MASK;
                return ppu.readRegister(ppuReadIndex);
            case APU_IO_START_ADDRESS: // 0x4000 - 0x4FFF: APU/IO and Cartridge
                // Now, check specific sub-ranges within this 4K block
                if (address <= APU_IO_END_ADDRESS) {
                    // APU/IO Registers (0x4000 - 0x401F)
                    return switch (address) {
                        case APU_STATUS_ADDRESS -> apu.readStatus();
                        case APU_CONTROLLER_1_ADDRESS -> (byte) (IO_OPEN_BUS | controller1.read());
                        case APU_CONTROLLER_2_ADDRESS ->
                                (byte) (IO_OPEN_BUS | (zapper == null ? controller2.read() : zapper.read(ppu)));
                        default -> IO_OPEN_BUS;
                    };
                }
                // Addresses 0x4020-0x4FFF fall through to cartridge
            default: // Catches 0x4020 - 0xFFFF (mostly Cartridge space)
                // Delegate to cartridge for read
                return cartridge.cpuRead(address);
        }
    }

    /**
     * Looks at the memory as the CPU sees it, without disturbing any device.
     * @return The byte, or -1 where even a read changes something, which is everywhere but in RAM and the cartridge.
     */
    public int peek(int address) {
        if (address >= PPU_REGISTERS_START && address < CARTRIDGE_MEMORY_START) {
            return -1;
        }
        byte value = address < PPU_REGISTERS_START ? cpuRam[address & RAM_MIRROR_MASK] : cartridge.getMapper().peek(address);
        return (cheats == null ? value : cheats.read(address, value)) & 0xFF;
    }

    /**
     * Writes a byte to the bus at the specified 16-bit address.
     */
    public void write(int address, byte data) {
        address &= ADDRESS_MASK_16BIT; // Ensure 16-bit address

        switch (address & ADDRESS_HIGH_BITS_MASK) { // Check the highest 4 bits
            case RAM_START_ADDRESS: // 0x0000 - 0x0FFF: CPU RAM and its mirror
            case RAM_START_ADDRESS + BLOCK_4KB_SIZE: // 0x1000 - 0x1FFF: CPU RAM mirror
                cpuRam[address & RAM_MIRROR_MASK] = data;
                break;
            case PPU_REGISTERS_START: // 0x2000 - 0x2FFF: PPU registers and its mirror
            case PPU_REGISTERS_START + BLOCK_4KB_SIZE: // 0x3000 - 0x3FFF: PPU mirror
                int ppuWriteIndex = (address - PPU_REGISTERS_START) & PPU_REGISTERS_MIRROR_MASK;
                ppu.writeRegister(ppuWriteIndex, data);
                if (address <= PPU_MASK_REGISTER) {
                    cartridge.getMapper().onPpuRegisterWrite(address, data & 0xFF);
                }
                break;
            case APU_IO_START_ADDRESS: // 0x4000 - 0x4FFF: APU/IO and Cartridge
                if (address <= APU_IO_END_ADDRESS) {
                    // APU/IO Registers (0x4000 - 0x401F)
                    if (address == APU_OAM_DMA_ADDRESS) {
                        runOamDma(data & 0xFF);
                    } else if (address == APU_CONTROLLER_1_ADDRESS) {
                        controller1.setStrobe((data & 1) != 0);
                        controller2.setStrobe((data & 1) != 0);
                    } else {
                        apu.writeRegister(address - APU_IO_START_ADDRESS, data);
                    }
                } else {
                    // Fallthrough to Cartridge if not APU/IO (within 0x4000 block)
                    cartridge.cpuWrite(address, data);
                }
                break;
            default: // Catches 0x5000 - 0xFFFF (mostly Cartridge space)
                // Delegate to cartridge for write
                cartridge.cpuWrite(address, data);
                break;
        }
    }

    /** @param cheats What changes the values that the CPU reads, or null for nothing. */
    public void setCheats(CheatDevice cheats) {
        this.cheats = cheats;
    }

    /** @param zapper The light gun that takes the place of the second controller, or null for none. */
    public void setZapper(Zapper zapper) {
        this.zapper = zapper;
    }

    public void sync(StateStream state) {
        state.sync(cpuRam);
        apu.sync(state);
        stallCycles = state.sync(stallCycles);
    }
}
