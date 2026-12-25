package dev.omatheusmesmo.selfmat.nes.emulator.netplay;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * How two emulators agree to play together. The guest tells which ROM it has. The host measures how far the guest is,
 * and sends the state of its console for both to start from.
 */
public final class Handshake {

    public static final int DEFAULT_PORT = 26502;

    private static final int SIGNATURE = 0x534D4E50;
    /** Must grow when the messages change, or when the emulation does: both sides must behave the same. */
    private static final int VERSION = 3;
    private static final int TIMEOUT_MILLIS = 8000;
    private static final int MAX_STATE_BYTES = 1 << 24;

    private static final int ACCEPTED = 0;
    private static final int OTHER_VERSION = 1;
    private static final int OTHER_ROM = 2;

    private static final int PINGS = 5;
    private static final double FRAME_NANOS = 1e9 / 60;
    private static final int MIN_DELAY = 2;
    private static final int MAX_DELAY = 15;

    /** What both consoles start with. */
    public record Start(Netplay netplay, Region region, byte[] state) {
    }

    private Handshake() {
    }

    /**
     * Waits for a guest with the same ROM. Others are turned away.
     * @param server Where guests arrive. Closing it stops waiting.
     */
    public static Start host(ServerSocket server, long romChecksum, Region region, byte[] state) throws IOException {
        while (true) {
            Socket socket = server.accept();
            try {
                Netplay netplay = welcome(socket, romChecksum, region, state);
                if (netplay != null) {
                    return new Start(netplay, region, state);
                }
            } catch (IOException e) {
                System.err.println("A guest could not join: " + e.getMessage());
            }
            socket.close();
        }
    }

    private static Netplay welcome(Socket socket, long romChecksum, Region region, byte[] state) throws IOException {
        prepare(socket);
        DataInputStream input = inputOf(socket);
        DataOutputStream output = outputOf(socket);
        if (input.readInt() != SIGNATURE) {
            throw new IOException("Not this emulator");
        }
        int answer = input.readInt() != VERSION ? OTHER_VERSION : input.readLong() != romChecksum ? OTHER_ROM : ACCEPTED;
        output.writeByte(answer);
        output.flush();
        if (answer != ACCEPTED) {
            return null;
        }
        int delay = measureDelay(input, output);
        output.writeByte(delay);
        output.writeByte(region.ordinal());
        output.writeInt(state.length);
        output.write(state);
        output.flush();
        input.readByte();
        return new Netplay(socket, input, output, 0, delay);
    }

    /** @return The frames that the buttons need to arrive in time, with one more for the bad moments. */
    private static int measureDelay(DataInputStream input, DataOutputStream output) throws IOException {
        long slowest = 0;
        for (int ping = 0; ping < PINGS; ping++) {
            long start = System.nanoTime();
            output.writeByte(ping);
            output.flush();
            input.readByte();
            slowest = Math.max(slowest, System.nanoTime() - start);
        }
        return Math.clamp((int) Math.ceil(slowest / 2.0 / FRAME_NANOS) + 1, MIN_DELAY, MAX_DELAY);
    }

    /**
     * Joins the game of a host.
     * @param socket Not connected yet. Closing it stops trying.
     * @throws IOException If it is not possible, with a message fit for the user.
     */
    public static Start join(Socket socket, InetSocketAddress host, long romChecksum) throws IOException {
        if (host.isUnresolved()) {
            throw new IOException("That address does not exist");
        }
        try {
            socket.connect(host, TIMEOUT_MILLIS);
        } catch (IOException e) {
            throw new IOException("Nobody is waiting at that address", e);
        }
        try {
            return enter(socket, romChecksum);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    private static Start enter(Socket socket, long romChecksum) throws IOException {
        prepare(socket);
        DataInputStream input = inputOf(socket);
        DataOutputStream output = outputOf(socket);
        output.writeInt(SIGNATURE);
        output.writeInt(VERSION);
        output.writeLong(romChecksum);
        output.flush();
        switch (input.readByte()) {
            case ACCEPTED -> { }
            case OTHER_VERSION -> throw new IOException("The other player has another version");
            case OTHER_ROM -> throw new IOException("The other player is in another game");
            default -> throw new IOException("That is not a game");
        }
        for (int ping = 0; ping < PINGS; ping++) {
            output.writeByte(input.readByte());
            output.flush();
        }
        int delay = Math.clamp(input.readByte(), MIN_DELAY, MAX_DELAY);
        int region = input.readByte();
        int length = input.readInt();
        if (region < 0 || region >= Region.values().length || length < 0 || length > MAX_STATE_BYTES) {
            throw new IOException("The other player sent something wrong");
        }
        byte[] state = input.readNBytes(length);
        output.writeByte(0);
        output.flush();
        return new Start(new Netplay(socket, input, output, 1, delay), Region.values()[region], state);
    }

    private static void prepare(Socket socket) throws IOException {
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(TIMEOUT_MILLIS);
    }

    private static DataInputStream inputOf(Socket socket) throws IOException {
        return new DataInputStream(new BufferedInputStream(socket.getInputStream()));
    }

    private static DataOutputStream outputOf(Socket socket) throws IOException {
        return new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }
}
