package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The 14-bit address space of the PPU: pattern tables on the cartridge ($0000-$1FFF), nametables in VRAM
 * ($2000-$3EFF) and palette RAM ($3F00-$3FFF).
 * <p>
 * The data uses the same lines as the low half of the address, so an access takes two dots: in the first one a latch
 * outside the PPU takes that half, and in the second one the data goes through. The high half has lines of its own,
 * which follow the PPU all the time. If it changes its mind between both dots, the address is made of two halves.
 */
public final class PpuBus {

    private static final int ADDRESS_MASK = 0x3FFF;
    private static final int LOW_ADDRESS = 0xFF;
    private static final int NAMETABLES_START = 0x2000;
    private static final int PALETTE_START = 0x3F00;
    private static final int NAMETABLE_SIZE = 0x0400;
    private static final int NAMETABLE_COUNT = 4;
    private static final int NAMETABLES_MASK = NAMETABLE_COUNT * NAMETABLE_SIZE - 1;
    private static final int PALETTE_SIZE = 32;

    private final Mapper mapper;
    private final byte[] vram = new byte[NAMETABLE_COUNT * NAMETABLE_SIZE];
    private final byte[] palette = new byte[PALETTE_SIZE];
    private int lowAddress;
    private int data;

    /**
     * @param cartridge The cartridge that provides the pattern tables and decides the nametable mirroring.
     */
    public PpuBus(ICartridge cartridge) {
        this.mapper = cartridge.getMapper();
    }

    /** The first dot of an access. The cartridge sees the address even if nothing is transferred later. */
    void latch(int address, long dot) {
        lowAddress = address & LOW_ADDRESS;
        announce(address, dot);
    }

    /** The second dot of a read, with the address that the PPU has in that moment. */
    int fetch(int address) {
        data = read(address & ~LOW_ADDRESS | lowAddress);
        return data;
    }

    /** The second dot of a write. */
    void store(int address, int value) {
        write(address & ~LOW_ADDRESS | lowAddress, value);
    }

    /**
     * Both dots at once, when two accesses overlap. The latch is open while the data goes through, so it keeps what the
     * last read left on the lines.
     */
    int fetchWithOpenLatch(int address) {
        lowAddress = data;
        return fetch(address);
    }

    /** @return The last byte that was read. */
    int data() {
        return data;
    }

    int read(int address) {
        address &= ADDRESS_MASK;
        if (address < NAMETABLES_START) {
            return mapper.ppuRead(address) & 0xFF;
        }
        if (address < PALETTE_START) {
            return mapper.readNametable(address & NAMETABLES_MASK, vram) & 0xFF;
        }
        return readPalette(address);
    }

    void write(int address, int data) {
        address &= ADDRESS_MASK;
        if (address < NAMETABLES_START) {
            mapper.ppuWrite(address, (byte) data);
        } else if (address < PALETTE_START) {
            mapper.writeNametable(address & NAMETABLES_MASK, (byte) data, vram);
        } else {
            palette[paletteIndex(address)] = (byte) (data & 0x3F);
        }
    }

    /**
     * Reads a palette entry directly, as the pixel output does.
     * @param index The entry, from 0 to 31. Higher bits are ignored.
     */
    int readPalette(int index) {
        return palette[paletteIndex(index)];
    }

    /** Shows an address to the cartridge. */
    void announce(int address, long dot) {
        mapper.onPpuAddress(address & ADDRESS_MASK, dot);
    }

    /**
     * Tells the cartridge what the next accesses are for.
     */
    void enter(PpuPhase phase) {
        mapper.onPpuPhase(phase);
    }

    /**
     * Entries $10, $14, $18 and $1C are the transparent color of the sprite palettes and share storage
     * with the same entry of the background palettes.
     */
    private static int paletteIndex(int address) {
        int index = address & (PALETTE_SIZE - 1);
        return (index & 0b11) == 0 ? index & 0x0F : index;
    }

    void sync(StateStream state) {
        state.sync(vram);
        state.sync(palette);
        lowAddress = state.sync(lowAddress);
        data = state.sync(data);
    }
}
