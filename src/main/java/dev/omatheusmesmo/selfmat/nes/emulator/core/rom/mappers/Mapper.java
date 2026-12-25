package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuPhase;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Abstract base class for all NES memory mappers.
 * Controls how CPU and PPU access cartridge's PRG and CHR memory.
 */
public abstract class Mapper {

    // --- Constants: Bank Sizes ---
    /** Standard size of a PRG ROM bank in bytes (16 KiB). */
    protected static final int PRG_BANK_SIZE_BYTES = 16 * 1024; // 16384
    /** Standard size of a CHR ROM/RAM bank in bytes (8 KiB). */
    protected static final int CHR_BANK_SIZE_BYTES = 8 * 1024;  // 8192

    // --- Constants: Standard NES Address Ranges ---
    /** Start address of the common CPU-mapped PRG RAM range. */
    protected static final int CPU_PRG_RAM_START = 0x6000;
    /** End address of the common CPU-mapped PRG RAM range. */
    protected static final int CPU_PRG_RAM_END = 0x7FFF;
    /** Start address of the standard CPU-mapped PRG ROM range. */
    protected static final int CPU_PRG_ROM_START = 0x8000;
    /** End address of the standard CPU-mapped PRG ROM range. */
    protected static final int CPU_PRG_ROM_END = 0xFFFF;
    /** Start address of the PPU-mapped CHR ROM/RAM range. */
    protected static final int PPU_CHR_START = 0x0000;
    /** End address of the PPU-mapped CHR ROM/RAM range (also serves as mask). */
    protected static final int PPU_CHR_END = 0x1FFF;

    // --- Fields ---
    /** The iNES mapper number. */
    protected final int mapperNumber;

    /** Number of 16KB PRG ROM banks. */
    protected final int prgBanks;

    /** Number of 8KB CHR ROM banks (0 indicates CHR RAM). */
    protected final int chrBanks;

    /** Indicates if the cartridge uses CHR RAM instead of CHR ROM. */
    protected final boolean isChrRam;

    /** Raw PRG ROM data. Needs to be populated via loadRomData(). */
    protected byte[] prgRomData;

    /** CHR data (ROM or RAM). Needs to be populated via loadRomData() or allocated if RAM. */
    protected byte[] chrData;

    /** PRG RAM data. Allocation might be needed in subclasses or based on flags. */
    protected byte[] prgRamData;

    /** Which of the boards that share the mapper number this is, or 0 when unknown. */
    protected int submapper;

    private byte openBus;

    /** The current nametable mirroring mode. */
    private MirroringMode mirroringMode;

    /**
     * Constructs a new Mapper instance.
     * Initializes metadata based on header info. Actual ROM data must be loaded separately.
     *
     * @param mapperNumber        The iNES mapper number.
     * @param prgRomSizeBytes     Total size of PRG ROM in bytes.
     * @param chrDataSizeBytes    Total size of CHR ROM/RAM in bytes (0 if CHR RAM is used).
     * @param isVerticalMirroring Initial mirroring type from the header.
     */
    public Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        this.mapperNumber = mapperNumber;
        this.isChrRam = (chrDataSizeBytes == 0);

        // Calculate banks using constants
        this.prgBanks = prgRomSizeBytes / PRG_BANK_SIZE_BYTES;

        if (this.isChrRam) {
            this.chrBanks = 0;
            // Standard CHR RAM size is 8KB
            this.chrData = new byte[CHR_BANK_SIZE_BYTES];
        } else {
            this.chrBanks = chrDataSizeBytes / CHR_BANK_SIZE_BYTES;
        }

        // Set initial mirroring mode based on header info
        this.mirroringMode = isVerticalMirroring ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL;
    }

    /**
     * Applies what only the newer headers tell. Must be called before {@link #loadRomData}.
     *
     * @param submapper   Which of the boards that share the mapper number this is, or 0 when unknown.
     * @param prgRamBytes The size of the program RAM, or 0 when unknown. The memory never gets smaller than the usual
     *                    size of the board, because many headers leave it out.
     * @param chrRamBytes The size of the pattern RAM, or 0 when unknown.
     */
    public final void configure(int submapper, int prgRamBytes, int chrRamBytes) {
        this.submapper = submapper;
        if (prgRamData != null && prgRamBytes > prgRamData.length) {
            prgRamData = new byte[prgRamBytes];
        }
        if (isChrRam && chrRamBytes > chrData.length) {
            chrData = new byte[chrRamBytes];
        }
    }

    /**
     * Loads the actual PRG and CHR ROM data arrays into the mapper.
     * Should be called after construction and after data is read from the file.
     * Ends with a {@link #reset()}, because bank offsets can only be computed once the ROM size is known.
     *
     * @param prgRomData The byte array containing the PRG ROM data.
     * @param chrRomData The byte array containing the CHR ROM data (used only if chrBanks > 0).
     */
    public void loadRomData(byte[] prgRomData, byte[] chrRomData) {
        this.prgRomData = prgRomData;
        // Only assign chrRomData if the cartridge uses CHR ROM.
        if (this.chrBanks > 0) {
            this.chrData = chrRomData;
        }
        reset();
    }

    // --- Abstract Core I/O Methods ---

    /**
     * Handles a CPU read request from the mapper's address range (typically $6000 - $FFFF).
     * Must be implemented by subclasses to perform mapping logic.
     * @param address The 16-bit CPU address.
     * @return The byte read from PRG ROM/RAM or mapper registers.
     */
    public abstract byte cpuRead(int address);

    /**
     * Handles a CPU write request to the mapper's address range (typically $6000 - $FFFF).
     * Must be implemented by subclasses to perform mapping logic.
     * @param address The 16-bit CPU address.
     * @param data The byte to write.
     */
    public abstract void cpuWrite(int address, byte data);

    /**
     * Handles a PPU read request from the CHR address range ($0000 - $1FFF).
     * Must be implemented by subclasses to perform mapping logic.
     * @param address The 14-bit PPU address.
     * @return The byte read from CHR ROM/RAM.
     */
    public abstract byte ppuRead(int address);

    /**
     * Handles a PPU write request to the CHR address range ($0000 - $1FFF).
     * Must be implemented by subclasses (mainly affects CHR RAM).
     * @param address The 14-bit PPU address.
     * @param data The byte to write.
     */
    public abstract void ppuWrite(int address, byte data);

    // --- Optional Methods for Advanced Mappers ---

    /**
     * Returns the current mirroring mode.
     * The PPU will call this to map nametable addresses correctly.
     * @return The current MirroringMode.
     */
    public final MirroringMode getMirroringMode() {
        return this.mirroringMode;
    }

    /**
     * Chooses which 1 KB bank of the console's VRAM answers for one of the four nametables.
     * @param table The nametable, from 0 to 3.
     * @return The VRAM bank. Only four-screen cartridges have banks 2 and 3.
     */
    public int nametableBank(int table) {
        return switch (mirroringMode) {
            case HORIZONTAL -> table >> 1;
            case VERTICAL -> table & 1;
            case SINGLE_SCREEN_LOWER -> 0;
            case SINGLE_SCREEN_UPPER -> 1;
            case FOUR_SCREEN -> table;
        };
    }

    /**
     * Reads the nametables. Most cartridges only choose a bank of the console's VRAM, but some have their own memory.
     * @param address The offset inside the four nametables, from $000 to $FFF.
     * @param vram The memory of the console.
     */
    public byte readNametable(int address, byte[] vram) {
        return vram[vramIndex(address)];
    }

    /**
     * Writes the nametables.
     * @param address The offset inside the four nametables, from $000 to $FFF.
     * @param vram The memory of the console.
     */
    public void writeNametable(int address, byte data, byte[] vram) {
        vram[vramIndex(address)] = data;
    }

    private int vramIndex(int address) {
        return nametableBank(address >> 10) << 10 | address & 0x3FF;
    }

    /**
     * Sets the mirroring mode. Called by concrete mapper implementations (e.g., MMC1, MMC3).
     * Ignored on four-screen cartridges, whose extra VRAM is hardwired.
     * @param mode The new mirroring mode to set.
     */
    protected final void setMirroringMode(MirroringMode mode) {
        if (this.mirroringMode != MirroringMode.FOUR_SCREEN) {
            this.mirroringMode = mode;
        }
    }

    /**
     * Declares that the cartridge carries its own VRAM for four independent nametables.
     */
    public void useFourScreenVram() {
        this.mirroringMode = MirroringMode.FOUR_SCREEN;
    }

    /** @param value What is on the data lines before the cartridge is read, below the program ROM. */
    public final void setOpenBus(byte value) {
        openBus = value;
    }

    /** @return What the CPU reads where the cartridge does not answer. */
    protected final byte openBus() {
        return openBus;
    }

    /**
     * @return The sound made by the cartridge in this CPU cycle, on the scale of the console's own mixer. A full
     * volume pulse channel of the console is about 0.15.
     */
    public double audioLevel() {
        return 0;
    }

    /**
     * Advances the cartridge by one CPU cycle, for chips that count time or make sound.
     * Default implementation does nothing.
     */
    public void clock() {
        // Override in specific mappers if needed
    }

    /**
     * Shows the mapper an address that the PPU puts on its bus. Mappers such as the MMC3 count changes of a single
     * address line to follow the picture.
     * @param address The 14-bit PPU address.
     * @param dot The number of PPU dots since power-on, to measure how long a line kept its level.
     */
    public void onPpuAddress(int address, long dot) {
        // Override in specific mappers if needed
    }

    /**
     * Tells the mapper that the PPU starts to use its bus for something else. Only called while the picture is on,
     * except for the end of the picture.
     */
    public void onPpuPhase(PpuPhase phase) {
        // Override in specific mappers if needed
    }

    /**
     * Shows the mapper a write to one of the first two PPU registers, which some chips copy to know its settings.
     * @param address Either $2000 or $2001.
     */
    public void onPpuRegisterWrite(int address, int value) {
        // Override in specific mappers if needed
    }

    /**
     * Tells whether the mapper is holding the CPU IRQ line. It stays asserted until the game acknowledges it.
     * @return true while an IRQ is pending, false otherwise.
     */
    public boolean irqPending() {
        return false;
    }

    /**
     * Resets the mapper's internal state to its default (power-on) state.
     * Subclasses should override to reset bank registers, counters, etc.
     */
    public void reset() {
        // Override in specific mappers if needed
    }

    /**
     * Looks at the program RAM and ROM, from $6000 on, as {@link #cpuRead(int)} does but without any effect on the board.
     */
    public byte peek(int address) {
        return cpuRead(address);
    }

    /**
     * @return The memory that a battery can preserve, shared with the mapper, or empty when the board has none.
     */
    public byte[] saveMemory() {
        return prgRamData == null ? new byte[0] : prgRamData;
    }

    // --- Basic Getters ---

    public int getMapperNumber() {
        return mapperNumber;
    }

    /**
     * Saves or loads the memory and the registers of the cartridge. Boards with registers add theirs.
     */
    public void sync(StateStream state) {
        mirroringMode = state.sync(mirroringMode, MirroringMode.values());
        openBus = (byte) state.sync(openBus);
        if (prgRamData != null) {
            state.sync(prgRamData);
        }
        if (isChrRam) {
            state.sync(chrData);
        }
    }
}
