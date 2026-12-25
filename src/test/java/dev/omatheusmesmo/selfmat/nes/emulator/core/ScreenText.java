package dev.omatheusmesmo.selfmat.nes.emulator.core;

/** Reads what a test program wrote on the screen, for the ones whose tile numbers are ASCII codes. */
public final class ScreenText {

    private static final int COLUMNS = 32;
    /** The registers of the PPU need some time after each access, which a program always gives them. */
    private static final int DOTS_BETWEEN_ACCESSES = 12;

    private ScreenText() {
    }

    /** Turns the picture off, so the game cannot go on after this. */
    public static String read(Nes nes, int row, int column, int length) {
        int address = 0x2000 + row * COLUMNS + column;
        write(nes, 0x2001, 0);
        nes.bus().read(0x2002);
        write(nes, 0x2006, address >> 8);
        write(nes, 0x2006, address);
        readData(nes);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append((char) readData(nes));
        }
        return text.toString();
    }

    private static void write(Nes nes, int address, int value) {
        nes.bus().write(address, (byte) value);
        wait(nes);
    }

    private static int readData(Nes nes) {
        int data = nes.bus().read(0x2007) & 0xFF;
        wait(nes);
        return data;
    }

    private static void wait(Nes nes) {
        for (int i = 0; i < DOTS_BETWEEN_ACCESSES; i++) {
            nes.ppu().clock();
        }
    }
}
