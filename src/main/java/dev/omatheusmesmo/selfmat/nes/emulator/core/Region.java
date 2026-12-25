package dev.omatheusmesmo.selfmat.nes.emulator.core;

/**
 * The versions of the console, one for each television system. A game made for one runs at the wrong speed, or not at
 * all, on the others.
 */
public enum Region {

    /** America and Japan, 60 pictures per second. */
    NTSC(1_789_772.5, 262, 241, 3, true),
    /** Europe and Australia, 50 pictures per second, with a slower CPU and more time between pictures. */
    PAL(1_662_607, 312, 241, 3.2, false),
    /** The famous clone of Eastern Europe: a PAL picture for games made for NTSC. */
    DENDY(1_773_448, 312, 291, 3, false);

    private static final int DOTS_PER_SCANLINE = 341;

    private final double cpuFrequency;
    private final int scanlines;
    private final int vblankScanline;
    private final double dotsPerCpuCycle;
    private final boolean shortOddFrames;

    Region(double cpuFrequency, int scanlines, int vblankScanline, double dotsPerCpuCycle, boolean shortOddFrames) {
        this.cpuFrequency = cpuFrequency;
        this.scanlines = scanlines;
        this.vblankScanline = vblankScanline;
        this.dotsPerCpuCycle = dotsPerCpuCycle;
        this.shortOddFrames = shortOddFrames;
    }

    /** @return CPU cycles per second. */
    public double cpuFrequency() {
        return cpuFrequency;
    }

    /** @return Scanlines per picture, including the ones that are not visible. */
    public int scanlines() {
        return scanlines;
    }

    /** @return The scanline where the PPU announces that the picture is over. */
    public int vblankScanline() {
        return vblankScanline;
    }

    /** @return Whether every second picture is one dot shorter while the PPU is rendering. */
    public boolean hasShortOddFrames() {
        return shortOddFrames;
    }

    /** @return Whether the PPU damages the sprite memory if its address is not at the start when the picture begins. */
    public boolean hasSpriteMemoryBug() {
        return this != PAL;
    }

    /** @return Whether the PPU advances 16 dots for every 5 CPU cycles, instead of 3 for each one. */
    public boolean hasUnevenCpuCycles() {
        return this == PAL;
    }

    /** @return Whether the sound chip is the European one. The one of the clone is like the NTSC one. */
    public boolean hasPalSound() {
        return this == PAL;
    }

    public double framesPerSecond() {
        double dotsPerFrame = DOTS_PER_SCANLINE * scanlines - (shortOddFrames ? 0.5 : 0);
        return cpuFrequency * dotsPerCpuCycle / dotsPerFrame;
    }
}
