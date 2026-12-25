package dev.omatheusmesmo.selfmat.nes.emulator.netplay;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CPU;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;

/**
 * Keeps two consoles in step, each on its own machine. A console only depends on its buttons, so both run the same
 * frames with the same buttons, and those are all that travels. What a player does takes effect some frames later on
 * both sides, which is the time it has to arrive. If it is not there yet, the game waits for it.
 */
public final class Netplay implements AutoCloseable {

    private static final int BUTTONS = 'B';
    private static final int CHECK = 'C';
    private static final int FRAMES_BETWEEN_CHECKS = 60;
    private static final int RAM_BYTES = 0x800;
    /** Far more than a well-behaved partner can be ahead. */
    private static final int MAX_PENDING = 256;
    private static final long PATIENCE_MILLIS = 4;
    private static final long NOTICEABLE_WAIT_NANOS = 500_000_000;

    private final Socket socket;
    private final DataInputStream input;
    private final DataOutputStream output;
    private final int player;
    private final Deque<Buttons> ours = new ArrayDeque<>();
    private final BlockingQueue<Buttons> theirs = new LinkedBlockingQueue<>();
    private final Deque<Integer> ourChecks = new ArrayDeque<>();
    private final BlockingQueue<Integer> theirChecks = new LinkedBlockingQueue<>();
    private long frame;
    private boolean sent;
    private volatile long waitingSince;
    private volatile boolean waiting;
    private volatile Buttons held = Buttons.NONE;
    private volatile String ending;

    /** @param delay How many frames pass until the buttons take effect. */
    Netplay(Socket socket, DataInputStream input, DataOutputStream output, int player, int delay) throws IOException {
        this.socket = socket;
        this.input = input;
        this.output = output;
        this.player = player;
        for (int i = 0; i < delay; i++) {
            ours.add(Buttons.NONE);
            theirs.add(Buttons.NONE);
        }
        socket.setSoTimeout(0);
        Thread.ofPlatform().daemon().name("nes-netplay").start(this::receive);
    }

    /** @return The player on this side, from 0. */
    public int player() {
        return player;
    }

    /** @param pressed What the player on this side holds, as in the controller. */
    public void hold(int pressed, int turbo) {
        held = new Buttons(pressed, turbo);
    }

    /** @return Why the game is no longer shared, if it is not. */
    public Optional<String> ending() {
        return Optional.ofNullable(ending);
    }

    /** @return Whether the other player has kept the game waiting long enough to notice. */
    public boolean isWaiting() {
        return waiting && System.nanoTime() - waitingSince > NOTICEABLE_WAIT_NANOS;
    }

    /**
     * Must be called before each frame.
     * @return Whether the buttons of both players are in the console, so that the frame can run.
     */
    public boolean startFrame(Nes nes) {
        if (ending != null) {
            return true;
        }
        try {
            if (!sent) {
                send(nes);
            }
            Buttons other = theirs.poll(PATIENCE_MILLIS, TimeUnit.MILLISECONDS);
            if (other == null) {
                noteWaiting();
                return false;
            }
            waiting = false;
            Buttons own = ours.remove();
            (player == 0 ? own : other).applyTo(nes.controller1());
            (player == 0 ? other : own).applyTo(nes.controller2());
            sent = false;
            frame++;
        } catch (IOException e) {
            end("The other player left");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            end("The game was interrupted");
        }
        return true;
    }

    private void noteWaiting() {
        if (!waiting) {
            waitingSince = System.nanoTime();
            waiting = true;
        }
    }

    private void send(Nes nes) throws IOException {
        Buttons now = held;
        output.writeByte(BUTTONS);
        output.writeByte(now.pressed());
        output.writeByte(now.turbo());
        if (frame % FRAMES_BETWEEN_CHECKS == 0) {
            int check = checksum(nes);
            output.writeByte(CHECK);
            output.writeInt(check);
            ourChecks.add(check);
        }
        output.flush();
        ours.add(now);
        sent = true;
        compareChecks();
    }

    private void compareChecks() {
        while (!ourChecks.isEmpty() && !theirChecks.isEmpty()) {
            if (!ourChecks.remove().equals(theirChecks.remove())) {
                end("The two games are no longer the same");
                return;
            }
        }
    }

    /** Leaves out the sound, whose decimals could differ between processors without any effect on the game. */
    private static int checksum(Nes nes) {
        CRC32 checksum = new CRC32();
        for (int address = 0; address < RAM_BYTES; address++) {
            checksum.update(nes.bus().peek(address));
        }
        CPU.Registers registers = nes.cpu().registers();
        checksum.update(registers.programCounter());
        checksum.update(registers.programCounter() >> 8);
        checksum.update(registers.stackPointer());
        checksum.update(nes.ppu().scanline());
        return (int) checksum.getValue();
    }

    private void receive() {
        try {
            while (ending == null) {
                switch (input.readByte()) {
                    case BUTTONS -> theirs.add(new Buttons(input.readUnsignedByte(), input.readUnsignedByte()));
                    case CHECK -> theirChecks.add(input.readInt());
                    default -> throw new IOException("Unknown message");
                }
                if (theirs.size() > MAX_PENDING || theirChecks.size() > MAX_PENDING) {
                    throw new IOException("Too many messages");
                }
            }
        } catch (IOException e) {
            end("The other player left");
        }
    }

    private synchronized void end(String reason) {
        if (ending == null) {
            ending = reason;
            waiting = false;
        }
        try {
            socket.close();
        } catch (IOException e) {
            System.err.println("Could not close the connection: " + e.getMessage());
        }
    }

    @Override
    public void close() {
        end("You are playing alone again");
    }
}
