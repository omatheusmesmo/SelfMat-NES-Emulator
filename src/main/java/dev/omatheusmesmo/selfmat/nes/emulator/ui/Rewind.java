package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The recent past of the game, as compressed states. When they fill the memory given to them the oldest ones go.
 */
final class Rewind {

    /** Going back one state per frame, this makes time go backwards at twice the normal speed. */
    static final int FRAMES_BETWEEN_STATES = 2;

    private final long maxBytes;
    private final Deque<Past> states = new ArrayDeque<>();
    private byte[] compressed = new byte[1 << 17];
    private long bytes;
    private int framesToSkip;

    /** @param maxBytes The memory for the past, or 0 to remember nothing. */
    Rewind(long maxBytes) {
        this.maxBytes = maxBytes;
    }

    /** Must be called after every frame. */
    void record(Nes nes) {
        if (maxBytes == 0 || framesToSkip-- > 0) {
            return;
        }
        framesToSkip = FRAMES_BETWEEN_STATES - 1;
        byte[] state = nes.saveState();
        Past past = new Past(compress(state), state.length);
        states.addLast(past);
        bytes += past.compressed().length;
        while (bytes > maxBytes) {
            bytes -= states.removeFirst().compressed().length;
        }
    }

    /**
     * Takes the console back to the latest state and forgets it.
     * @return Whether there was one.
     */
    boolean stepBack(Nes nes) {
        Past past = states.pollLast();
        if (past == null) {
            return false;
        }
        bytes -= past.compressed().length;
        framesToSkip = 0;
        nes.loadState(expand(past));
        return true;
    }

    private byte[] compress(byte[] state) {
        if (compressed.length < state.length + state.length / 8) {
            compressed = new byte[state.length + state.length / 8];
        }
        try (Deflater deflater = new Deflater(Deflater.BEST_SPEED)) {
            deflater.setInput(state);
            deflater.finish();
            int length = deflater.deflate(compressed);
            if (!deflater.finished()) {
                throw new IllegalStateException("The state of the console is too large to rewind");
            }
            return Arrays.copyOf(compressed, length);
        }
    }

    private static byte[] expand(Past past) {
        byte[] state = new byte[past.length()];
        try (Inflater inflater = new Inflater()) {
            inflater.setInput(past.compressed());
            inflater.inflate(state);
            return state;
        } catch (DataFormatException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Past(byte[] compressed, int length) {
    }
}
