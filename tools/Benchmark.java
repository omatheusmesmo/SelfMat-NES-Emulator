import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;

import java.nio.file.Path;

/**
 * Measures how many frames per second the console can run, without a window. The best round is the one that other
 * programs disturbed the least.
 *
 * <p>Usage: {@code java -cp target/classes tools/Benchmark.java <rom>...}
 */
public class Benchmark {

    private static final int WARM_UP_FRAMES = 3000;
    private static final int ROUNDS = 12;
    private static final int FRAMES_PER_ROUND = 300;

    public static void main(String[] roms) throws Exception {
        short[] samples = new short[Apu.SAMPLE_RATE / 10];
        for (String rom : roms) {
            Nes nes = new Nes(new RomLoader().loadRom(rom));
            run(nes, samples, WARM_UP_FRAMES);
            long best = Long.MAX_VALUE;
            for (int round = 0; round < ROUNDS; round++) {
                long start = System.nanoTime();
                run(nes, samples, FRAMES_PER_ROUND);
                best = Math.min(best, System.nanoTime() - start);
            }
            double framesPerSecond = FRAMES_PER_ROUND * 1e9 / best;
            System.out.printf("%s: %.0f frames per second, %.1f times the speed of the console%n",
                    Path.of(rom).getFileName(), framesPerSecond, framesPerSecond / nes.region().framesPerSecond());
        }
    }

    private static void run(Nes nes, short[] samples, int frames) {
        for (int frame = 0; frame < frames; frame++) {
            nes.runFrame();
            nes.apu().drainSamples(samples);
        }
    }
}
