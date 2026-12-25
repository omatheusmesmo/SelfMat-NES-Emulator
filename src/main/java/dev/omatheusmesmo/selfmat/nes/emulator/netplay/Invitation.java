package dev.omatheusmesmo.selfmat.nes.emulator.netplay;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;

import java.io.Closeable;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * An attempt to play together that goes on while the interface does something else.
 */
public final class Invitation implements AutoCloseable {

    private final Closeable connection;
    private final boolean hosting;
    private final CompletableFuture<Handshake.Start> start = new CompletableFuture<>();
    private volatile boolean cancelled;

    private Invitation(Closeable connection, boolean hosting, Callable<Handshake.Start> handshake) {
        this.connection = connection;
        this.hosting = hosting;
        Thread.ofPlatform().daemon().name("nes-invitation").start(() -> attempt(handshake));
    }

    /** Waits for another player to come. */
    public static Invitation host(int port, long romChecksum, Region region, byte[] state) throws IOException {
        ServerSocket server = new ServerSocket(port, 1);
        return new Invitation(server, true, () -> {
            try (server) {
                return Handshake.host(server, romChecksum, region, state);
            }
        });
    }

    /** Goes to where another player is waiting. */
    public static Invitation join(Destination destination, long romChecksum) {
        Socket socket = new Socket();
        return new Invitation(socket, false,
                () -> Handshake.join(socket, new InetSocketAddress(destination.host(), destination.port()), romChecksum));
    }

    private void attempt(Callable<Handshake.Start> handshake) {
        try {
            Handshake.Start result = handshake.call();
            start.complete(result);
            if (cancelled) {
                result.netplay().close();
            }
        } catch (Exception e) {
            start.completeExceptionally(e);
        }
    }

    public boolean isHosting() {
        return hosting;
    }

    /**
     * @return How to start, once there is another player.
     * @throws IOException If the attempt failed, with a message fit for the user.
     */
    public Optional<Handshake.Start> start() throws IOException {
        try {
            return Optional.ofNullable(start.getNow(null));
        } catch (CompletionException e) {
            throw new IOException(e.getCause().getMessage(), e.getCause());
        }
    }

    @Override
    public void close() {
        cancelled = true;
        try {
            connection.close();
        } catch (IOException e) {
            System.err.println("Could not close the connection: " + e.getMessage());
        }
        if (start.isDone() && !start.isCompletedExceptionally()) {
            start.join().netplay().close();
        }
    }

    /** Where a host waits. */
    public record Destination(String host, int port) {

        /** Understands a name or an address, with a port after a colon if it is not the usual one. */
        public static Optional<Destination> parse(String text) {
            try {
                URI uri = new URI("nes://" + text.strip());
                boolean onlyHost = uri.getHost() != null && uri.getUserInfo() == null && uri.getPath().isEmpty();
                int port = uri.getPort() < 0 ? Handshake.DEFAULT_PORT : uri.getPort();
                return onlyHost && port > 0 && port <= 0xFFFF ? Optional.of(new Destination(uri.getHost(), port)) : Optional.empty();
            } catch (URISyntaxException e) {
                return Optional.empty();
            }
        }
    }

    /** @return The addresses of this computer that the other player can write. */
    public static List<String> addresses() {
        try {
            return NetworkInterface.networkInterfaces().filter(Invitation::isUp)
                    .flatMap(network -> network.getInterfaceAddresses().stream()).map(InterfaceAddress::getAddress)
                    .filter(Inet4Address.class::isInstance).map(address -> address.getHostAddress()).sorted().toList();
        } catch (SocketException e) {
            return List.of();
        }
    }

    private static boolean isUp(NetworkInterface network) {
        try {
            return network.isUp() && !network.isLoopback() && !network.isVirtual();
        } catch (SocketException e) {
            return false;
        }
    }
}
