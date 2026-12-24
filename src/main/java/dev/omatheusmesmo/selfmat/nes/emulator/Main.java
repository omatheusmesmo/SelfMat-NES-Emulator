package dev.omatheusmesmo.selfmat.nes.emulator;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.App;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.SdlNotFoundException;

import java.nio.file.Path;

public class Main {

    /**
     * Opens the emulator.
     * @param args Optionally, the path of a ROM to play or of a folder with ROMs.
     */
    public static void main(String[] args) {
        try {
            App.run(args.length > 0 ? Path.of(args[0]) : null);
        } catch (ExceptionInInitializerError e) {
            if (!(e.getCause() instanceof SdlNotFoundException)) {
                throw e;
            }
            System.err.println(e.getCause().getMessage());
            System.exit(1);
        }
    }
}
