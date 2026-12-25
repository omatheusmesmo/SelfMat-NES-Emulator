package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * The SelfMat identity. Neutrals are its own warm night tones. Accents are colors the console can output,
 * named after their number in the PPU palette.
 */
final class Theme {

    static final int GROUND = 0x15111D;
    static final int PANEL = 0x211A2C;
    static final int LINE = 0x3D3350;
    static final int TEXT = 0xECEEEC;
    static final int SOFT = 0xC9C0D6;
    static final int DIM = 0x9A8FAB;

    /** $37: the light of the first scanlines. */
    static final int CREAM = 0xE4C490;
    /** $26: whatever is chosen. */
    static final int CORAL = 0xEC6A64;
    /** $23: the glow of the last scanlines. */
    static final int VIOLET = 0xB062EC;
    /** $3B: something is running. */
    static final int MINT = 0x98E2B4;

    private Theme() {
    }
}
