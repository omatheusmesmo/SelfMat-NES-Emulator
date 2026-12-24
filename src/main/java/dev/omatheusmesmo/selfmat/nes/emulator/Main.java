package dev.omatheusmesmo.selfmat.nes.emulator;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.EmulatorWindow;

import javax.swing.SwingUtilities;
import java.io.File;

public class Main {

    /**
     * Opens the emulator window.
     * @param args Optionally, the path of the ROM to start with.
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            EmulatorWindow window = new EmulatorWindow();
            window.show();
            if (args.length > 0) {
                window.open(new File(args[0]));
            }
        });
    }
}
