package dev.omatheusmesmo.selfmat.nes.emulator.netplay;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class NetplayTest {

    private static final long ROM = 1234;
    /** Reads both controllers over and over, and mixes what it sees into $12, so no difference is ever forgotten. */
    private static final int[] PROGRAM = {
            0xA9, 0x01, 0x8D, 0x16, 0x40, 0xA9, 0x00, 0x8D, 0x16, 0x40,
            0xA2, 0x08,
            0xAD, 0x16, 0x40, 0x4A, 0x26, 0x10,
            0xAD, 0x17, 0x40, 0x4A, 0x26, 0x11,
            0xCA, 0xD0, 0xF1,
            0xA5, 0x12, 0x0A, 0x65, 0x10, 0x65, 0x11, 0x65, 0x11, 0x85, 0x12,
            0x4C, 0x00, 0x80
    };

    @TempDir
    Path directory;

    private Nes console() throws IOException {
        byte[] rom = InesImage.build(1, 1, 0, 0);
        for (int i = 0; i < PROGRAM.length; i++) {
            rom[16 + i] = (byte) PROGRAM[i];
        }
        rom[16 + 0x3FFC] = 0x00;
        rom[16 + 0x3FFD] = (byte) 0x80;
        Path file = directory.resolve("program.nes");
        Files.write(file, rom);
        return new Nes(new RomLoader().loadRom(file.toString()));
    }

    private record Pair(Handshake.Start host, Handshake.Start guest) {
    }

    private Pair connect(byte[] state) throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<Handshake.Start> host = async(() -> Handshake.host(server, ROM, Region.PAL, state));
            Handshake.Start guest = joinAt(server, ROM);
            return new Pair(host.get(5, TimeUnit.SECONDS), guest);
        }
    }

    private static Handshake.Start joinAt(ServerSocket server, long rom) throws IOException {
        return Handshake.join(new Socket(), new InetSocketAddress("127.0.0.1", server.getLocalPort()), rom);
    }

    private interface Task<T> {
        T run() throws Exception;
    }

    private static <T> CompletableFuture<T> async(Task<T> task) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Thread.ofPlatform().daemon().start(() -> {
            try {
                result.complete(task.run());
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    /** Plays with buttons that change at random, at the pace that the other side allows. */
    private static byte[] play(Nes nes, Netplay netplay, int seed, int frames) {
        Random random = new Random(seed);
        for (int frame = 0; frame < frames; frame++) {
            netplay.hold(random.nextInt(256), random.nextInt(4));
            while (!netplay.startFrame(nes)) {
                Thread.onSpinWait();
            }
            nes.runFrame();
        }
        return nes.saveState();
    }

    @Test
    @DisplayName("two consoles that only exchange buttons stay the same, from the state of the host on")
    void staysInStep() throws Exception {
        Nes first = console();
        Nes second = console();
        for (int i = 0; i < 40; i++) {
            first.controller1().setPressed(i);
            first.runFrame();
        }
        Pair pair = connect(first.saveState());
        assertEquals(Region.PAL, pair.guest().region());
        assertEquals(0, pair.host().netplay().player());
        assertEquals(1, pair.guest().netplay().player());
        second.loadState(pair.guest().state());

        CompletableFuture<byte[]> hostState = async(() -> play(first, pair.host().netplay(), 1, 400));
        byte[] guestState = play(second, pair.guest().netplay(), 2, 400);

        assertArrayEquals(hostState.get(10, TimeUnit.SECONDS), guestState);
        assertEquals(Optional.empty(), pair.host().netplay().ending());
        Nes alone = console();
        alone.loadState(pair.host().state());
        for (int i = 0; i < 400; i++) {
            alone.runFrame();
        }
        assertNotEquals(alone.bus().peek(0x12) << 8 | alone.bus().peek(0x10), second.bus().peek(0x12) << 8 | second.bus().peek(0x10));
        pair.host().netplay().close();
    }

    @Test
    @DisplayName("the game waits for the other player, and is free again when they leave")
    void waitsAndEnds() throws Exception {
        Nes first = console();
        Pair pair = connect(first.saveState());
        Netplay host = pair.host().netplay();
        int frames = 0;
        while (host.startFrame(first)) {
            frames++;
        }
        assertTrue(frames >= 2 && frames <= 15, "ran " + frames + " frames without the other player");
        assertFalse(host.startFrame(first));

        pair.guest().netplay().close();
        while (host.ending().isEmpty()) {
            Thread.onSpinWait();
        }

        assertTrue(host.startFrame(first));
        assertEquals(Optional.of("The other player left"), host.ending());
    }

    @Test
    @DisplayName("two games that became different are not played as if they were the same")
    void noticesDifferences() throws Exception {
        Nes first = console();
        Nes second = console();
        Pair pair = connect(first.saveState());
        second.bus().write(0x0300, (byte) 1);

        CompletableFuture<byte[]> hostRun = async(() -> play(first, pair.host().netplay(), 1, 100));
        play(second, pair.guest().netplay(), 2, 100);
        hostRun.get(10, TimeUnit.SECONDS);

        assertTrue(pair.host().netplay().ending().isPresent());
        assertTrue(pair.guest().netplay().ending().isPresent());
    }

    @Test
    @DisplayName("strangers and players of other games are turned away, and the host goes on waiting")
    void turnsOthersAway() throws Exception {
        byte[] state = {1, 2, 3};
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<Handshake.Start> host = async(() -> Handshake.host(server, ROM, Region.NTSC, state));
            try (Socket stranger = new Socket("127.0.0.1", server.getLocalPort())) {
                stranger.getOutputStream().write("GET / HTTP/1.1\r\n\r\n".getBytes());
                assertEquals(-1, stranger.getInputStream().read());
            } catch (SocketException reset) {
                assertFalse(host.isDone());
            }
            IOException refusal = assertThrows(IOException.class, () -> joinAt(server, ROM + 1));
            assertEquals("The other player is in another game", refusal.getMessage());

            Handshake.Start guest = joinAt(server, ROM);

            assertArrayEquals(state, guest.state());
            host.get(5, TimeUnit.SECONDS).netplay().close();
        }
    }

    @Test
    @DisplayName("a state much larger than the ones of cartridges arrives whole")
    void sendsLargeStates() throws Exception {
        byte[] state = new byte[2_000_000];
        new Random(3).nextBytes(state);

        Pair pair = connect(state);

        assertArrayEquals(state, pair.guest().state());
        pair.host().netplay().close();
    }

    @Test
    @DisplayName("an invitation can be cancelled while it waits, and tells when nobody is there")
    void invitations() throws Exception {
        int port;
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        Invitation host = Invitation.host(port, ROM, Region.NTSC, new byte[0]);
        assertEquals(Optional.empty(), host.start());
        host.close();
        Invitation guest = Invitation.join(new Invitation.Destination("127.0.0.1", port), ROM);

        IOException failure = assertThrows(IOException.class, () -> {
            while (guest.start().isEmpty()) {
                Thread.onSpinWait();
            }
        });
        assertEquals("Nobody is waiting at that address", failure.getMessage());
    }

    @Test
    @DisplayName("an address may have a port, and anything else is refused")
    void parsesDestinations() {
        assertEquals(Optional.of(new Invitation.Destination("192.168.0.7", Handshake.DEFAULT_PORT)), Invitation.Destination.parse(" 192.168.0.7 "));
        assertEquals(Optional.of(new Invitation.Destination("my-pc.local", 5000)), Invitation.Destination.parse("my-pc.local:5000"));
        assertEquals(Optional.of(new Invitation.Destination("[::1]", 7)), Invitation.Destination.parse("[::1]:7"));
        for (String wrong : new String[] {"", "a b", "host:99999", "host/path", "me@host", ":80"}) {
            assertEquals(Optional.empty(), Invitation.Destination.parse(wrong), wrong);
        }
    }
}
