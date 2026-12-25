package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Takes the place of the speaker of the emulator while the tour is recorded. It queues the samples in the same way, but
 * writes each one on a tape, at its moment of the recording.
 */
public final class Speaker {

    public static final int RATE = 44_100;

    private static final int CHANNELS = 2;
    private static final int LONGEST_TOUR_IN_SECONDS = 300;
    private static final short[] TAPE = new short[RATE * CHANNELS * LONGEST_TOUR_IN_SECONDS];

    private static volatile long start;
    private static long end;

    private final int cushion;
    private final int fullQueue;
    private float gain = 1;

    public Speaker(int sampleRate) {
        if (sampleRate != RATE) {
            throw new IllegalArgumentException("The tape has " + RATE + " samples per second, not " + sampleRate);
        }
        cushion = sampleRate / 25;
        fullQueue = sampleRate / 8;
    }

    /** @param nanoTime When the first picture of the video is taken. */
    public static void startTape(long nanoTime) {
        start = nanoTime;
    }

    public static void saveTape(Path file, double seconds) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate((int) (seconds * RATE) * CHANNELS * Short.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        bytes.asShortBuffer().put(TAPE, 0, bytes.capacity() / Short.BYTES);
        Files.write(file, bytes.array());
    }

    public synchronized void play(short[] samples, int count) {
        if (start == 0) {
            return;
        }
        long now = now();
        long queued = Math.max(0, end - now);
        if (queued == 0) {
            end = now + cushion;
        }
        if (queued < fullQueue && (end + count) * CHANNELS < TAPE.length) {
            for (int i = 0; i < count * CHANNELS; i++) {
                TAPE[(int) end * CHANNELS + i] = (short) (samples[i] * gain);
            }
            end += count;
        }
    }

    public synchronized void setVolume(int percent) {
        gain = percent / 100f * (percent / 100f);
    }

    public synchronized void silence() {
        long now = now();
        for (long i = now * CHANNELS; i < end * CHANNELS; i++) {
            TAPE[(int) i] = 0;
        }
        end = Math.min(end, now);
    }

    private static long now() {
        return start == 0 ? 0 : (System.nanoTime() - start) * RATE / 1_000_000_000L;
    }
}
