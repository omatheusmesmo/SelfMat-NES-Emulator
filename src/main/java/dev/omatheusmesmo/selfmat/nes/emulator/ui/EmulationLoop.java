package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Debugger;

import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Runs a console on its own thread at the frame rate of its region. The console is only touched by that thread, so
 * the other methods leave requests that the loop serves between frames.
 */
final class EmulationLoop {

    private static final double NANOS_PER_SECOND = 1e9;
    private static final long MAX_LAG_NANOS = 80_000_000;

    private final Nes nes;
    private final Debugger debugger;
    private final Rewind rewind;
    private final long frameNanos;
    private final Consumer<Nes> onFrame;
    private final Consumer<RuntimeException> onFailure;
    private final Thread thread = new Thread(this::run, "nes-emulation");

    private volatile boolean running = true;
    private volatile boolean paused;
    private volatile boolean frameWanted;
    private volatile boolean atBreakpoint;
    private volatile Speed speed = Speed.NORMAL;
    private volatile FastForward fastForward = FastForward.QUADRUPLE;
    private volatile Predicate<Nes> gate = console -> true;
    private final ReentrantLock console = new ReentrantLock(true);

    /**
     * @param rewind Remembers the past, for {@link Speed#REWIND}.
     * @param onFrame Receives the console after each frame, on the emulation thread, to take its picture and sound.
     * @param onFailure Receives the error that stopped the emulation, on the emulation thread.
     */
    EmulationLoop(Nes nes, Rewind rewind, Consumer<Nes> onFrame, Consumer<RuntimeException> onFailure) {
        this.nes = nes;
        this.debugger = new Debugger(nes);
        this.frameNanos = (long) (NANOS_PER_SECOND / nes.region().framesPerSecond());
        this.rewind = rewind;
        this.onFrame = onFrame;
        this.onFailure = onFailure;
        thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    Speed speed() {
        return speed;
    }

    void setSpeed(Speed speed) {
        this.speed = speed;
    }

    FastForward fastForward() {
        return fastForward;
    }

    void setFastForward(FastForward fastForward) {
        this.fastForward = fastForward;
    }

    /** @param gate Asked before each frame, on the emulation thread, whether the frame can run already. */
    void setGate(Predicate<Nes> gate) {
        this.gate = gate;
    }

    void setPaused(boolean paused) {
        this.paused = paused;
        frameWanted = false;
        atBreakpoint = false;
    }

    /** Runs only one frame of a paused console. */
    void advanceFrame() {
        frameWanted = true;
    }

    /** @return What runs the console. It must only be used inside {@link #withConsole(Function)}. */
    Debugger debugger() {
        return debugger;
    }

    /** @return Whether the loop paused by itself, in the middle of a frame. */
    boolean isAtBreakpoint() {
        return atBreakpoint;
    }

    /**
     * Uses the console from another thread, between two frames.
     */
    <T> T withConsole(Function<Nes, T> action) {
        console.lock();
        try {
            return action.apply(nes);
        } finally {
            console.unlock();
        }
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
        try {
            long deadline = System.nanoTime();
            while (running) {
                if (!paused || frameWanted) {
                    frameWanted = false;
                    withConsole(this::runFrame);
                }
                deadline = waitUntil(deadline + (speed == Speed.FAST ? frameNanos / fastForward.factor() : frameNanos));
            }
        } catch (RuntimeException e) {
            onFailure.accept(e);
        }
    }

    /** Going back also runs a frame, which draws the picture of the restored state. */
    private Void runFrame(Nes nes) {
        if (!gate.test(nes)) {
            return null;
        }
        boolean backwards = speed == Speed.REWIND;
        if (backwards && !rewind.stepBack(nes)) {
            return null;
        }
        if (backwards) {
            nes.runFrame();
        } else if (debugger.runFrame()) {
            rewind.record(nes);
        } else {
            paused = true;
            atBreakpoint = true;
        }
        onFrame.accept(nes);
        return null;
    }

    /**
     * Sleeps until the given time. After a long stall it starts over instead of rushing to catch up.
     */
    private static long waitUntil(long deadline) {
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
