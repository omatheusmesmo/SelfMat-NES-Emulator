import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;

/**
 * Plays ROMs without a window, so that an instrumented executable records which paths of the emulator are hot.
 */
public class NativeProfile {

    private static final int FRAMES = 400;
    private static final int START_PRESSED_AT = 100;
    private static final int START_RELEASED_AT = 110;

    public static void main(String[] roms) throws Exception {
        short[] samples = new short[Apu.SAMPLE_RATE / 10];
        for (String rom : roms) {
            Nes nes = new Nes(new RomLoader().loadRom(rom));
            for (int frame = 0; frame < FRAMES; frame++) {
                if (frame == START_PRESSED_AT || frame == START_RELEASED_AT) {
                    nes.controller1().setPressed(Button.START, frame == START_PRESSED_AT);
                }
                nes.runFrame();
                nes.apu().drainSamples(samples);
            }
        }
    }
}
