package ch.zako.cheathunter.core.outbound;

import ch.zako.cheathunter.core.config.BackendSettings;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.SneakyThrows;
import lombok.experimental.FieldDefaults;
import org.slf4j.Logger;

// HttpClient has no SOCKS and blocks proxy passwords JVM-wide, so it talks to this loopback relay instead
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ProxyTunnel extends ProxySelector implements AutoCloseable {
    private static final int TIMEOUT = 10_000;

    BackendSettings settings;
    Logger logger;
    ServerSocket server;
    Set<Socket> open = ConcurrentHashMap.newKeySet();

    @SneakyThrows(IOException.class)
    public ProxyTunnel(BackendSettings settings, Logger logger) {
        this.settings = settings;
        this.logger = logger;
        server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        daemon(this::accept);
    }

    @Override
    public List<Proxy> select(URI uri) {
        InetSocketAddress relay = new InetSocketAddress(server.getInetAddress(), server.getLocalPort());
        return List.of(new Proxy(Proxy.Type.HTTP, relay));
    }

    @Override
    public void connectFailed(URI uri, SocketAddress address, IOException error) {}

    @Override
    @SneakyThrows(IOException.class)
    public void close() {
        server.close();
        open.forEach(this::drop);
    }

    @SneakyThrows(InterruptedException.class)
    private void accept() {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                daemon(() -> relay(client));
            } catch (IOException e) {
                if (!server.isClosed()) {
                    logger.warn("Proxy relay cannot accept a connection: {}", e.toString());
                    TimeUnit.SECONDS.sleep(1);
                }
            }
        }
    }

    // only ever leads to the backend, whatever the local caller asks for
    private void relay(Socket client) {
        Socket upstream = new Socket();
        open.add(client);
        open.add(upstream);
        try {
            client.setSoTimeout(TIMEOUT);
            ProxyHandshake.head(client.getInputStream());
            upstream.connect(
                    new InetSocketAddress(
                            settings.proxy().host(), settings.proxy().port()),
                    TIMEOUT);
            upstream.setSoTimeout(TIMEOUT);
            int port = settings.url().getPort();
            ProxyHandshake.open(upstream, settings.proxy(), settings.url().getHost(), port < 0 ? 443 : port);
            upstream.setSoTimeout(0);
            client.setSoTimeout(0);
            client.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            daemon(() -> pipe(upstream, client));
            pipe(client, upstream);
        } catch (IOException e) {
            // closing without an answer makes HttpClient fail the request
            if (!server.isClosed()) {
                logger.warn("Cannot connect through the {}: {}", settings.proxy(), e.toString());
            }
            drop(client);
            drop(upstream);
        }
    }

    private void pipe(Socket from, Socket to) {
        try {
            from.getInputStream().transferTo(to.getOutputStream());
        } catch (IOException ignored) {
            // either side hanging up ends the tunnel
        } finally {
            drop(from);
            drop(to);
        }
    }

    private void drop(Socket socket) {
        open.remove(socket);
        try {
            socket.close();
        } catch (IOException ignored) {
            // already gone
        }
    }

    private static void daemon(Runnable task) {
        Thread thread = new Thread(task, "CheatHunter proxy");
        thread.setDaemon(true);
        thread.start();
    }
}
