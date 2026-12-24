package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;

import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * Runs a console on its own thread at the NTSC frame rate. The console is only touched by that thread, so
 * the other methods leave requests that the loop serves between frames.
 */
final class EmulationLoop {

    private static final double FRAMES_PER_SECOND = 60.0988;
    private static final long FRAME_NANOS = (long) (1_000_000_000 / FRAMES_PER_SECOND);
    private static final long MAX_LAG_NANOS = 5 * FRAME_NANOS;

    private final Nes nes;
    private final Consumer<int[]> onFrame;
    private final Consumer<RuntimeException> onFailure;
    private final Thread thread = new Thread(this::run, "nes-emulation");

    private volatile boolean running = true;
    private volatile boolean paused;
    private volatile boolean resetRequested;

    /**
     * @param onFrame Receives the live frame buffer after each frame, on the emulation thread.
     * @param onFailure Receives the error that stopped the emulation, on the emulation thread.
     */
    EmulationLoop(Nes nes, Consumer<int[]> onFrame, Consumer<RuntimeException> onFailure) {
        this.nes = nes;
        this.onFrame = onFrame;
        this.onFailure = onFailure;
        thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    void setPaused(boolean paused) {
        this.paused = paused;
    }

    void requestReset() {
        resetRequested = true;
    }

    /**
     * Stops the loop and waits for the frame in progress to finish.
     */
    void stop() {
        running = false;
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void run() {
        try (AudioOutput audio = new AudioOutput()) {
            long deadline = System.nanoTime();
            while (running) {
                if (resetRequested) {
                    resetRequested = false;
                    nes.reset();
                }
                if (!paused) {
                    nes.runFrame();
                    onFrame.accept(nes.ppu().frameBuffer());
                    audio.play(nes.apu());
                }
                deadline = waitForNextFrame(deadline);
            }
        } catch (RuntimeException e) {
            onFailure.accept(e);
        }
    }

    /**
     * Sleeps until the next frame is due. After a long stall it starts over instead of rushing to catch up.
     */
    private static long waitForNextFrame(long previousDeadline) {
        long deadline = previousDeadline + FRAME_NANOS;
        long now = System.nanoTime();
        if (now - deadline > MAX_LAG_NANOS) {
            return now;
        }
        while (deadline - now > 0) {
            LockSupport.parkNanos(deadline - now);
            now = System.nanoTime();
        }
        return deadline;
    }
}
