package ch.zako.cheathunter.core.outbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendHttp;
import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.config.ProxySettings;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

class ProxyTunnelTest {
    // never resolves, so only the proxy can make sense of it
    private static final String REMOTE = "backend.invalid";
    private static final String KEY = "server-key";

    private static SSLContext tls;

    private final List<AutoCloseable> opened = new CopyOnWriteArrayList<>();
    private final AtomicInteger reached = new AtomicInteger();
    private final List<String> asked = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void certificate(@TempDir Path directory) throws Exception {
        Path store = directory.resolve("test.p12");
        char[] pass = "changeit".toCharArray();
        Process keytool = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "keytool")
                                .toString(),
                        "-genkeypair",
                        "-keyalg",
                        "EC",
                        "-alias",
                        "test",
                        "-dname",
                        "CN=test",
                        "-ext",
                        "SAN=dns:" + REMOTE + ",dns:localhost",
                        "-storetype",
                        "PKCS12",
                        "-keystore",
                        store.toString(),
                        "-storepass",
                        "changeit")
                .inheritIO()
                .start();
        assertEquals(0, keytool.waitFor());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            keys.load(in, pass);
        }
        KeyManagerFactory own = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        own.init(keys, pass);
        TrustManagerFactory trusted = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trusted.init(keys);
        tls = SSLContext.getInstance("TLS");
        tls.init(own.getKeyManagers(), trusted.getTrustManagers(), null);
    }

    @AfterEach
    void stop() throws Exception {
        for (AutoCloseable resource : opened) {
            resource.close();
        }
    }

    @ParameterizedTest
    @EnumSource
    void carriesHttpAndWebSocket(ProxySettings.Type type) throws Exception {
        int backend = backend();
        BackendSettings settings = settings(REMOTE, backend, type, proxy(type, backend), "secret");
        HttpClient client = client(settings);

        BackendHttp.Reply reply = new BackendHttp(client, settings)
                .call(Action.GET_CHECK, "en", "{}")
                .get(20, TimeUnit.SECONDS);
        assertEquals(new BackendHttp.Reply(200, "ok"), reply);
        CompletableFuture<String> message = new CompletableFuture<>();
        open(client, settings, message).get(20, TimeUnit.SECONDS);
        assertEquals("hi", message.get(20, TimeUnit.SECONDS));

        assertEquals(List.of(REMOTE + ":" + backend, REMOTE + ":" + backend), asked);
    }

    @ParameterizedTest
    @EnumSource
    void wrongPasswordNeverGoesDirect(ProxySettings.Type type) throws Exception {
        int backend = backend();
        failsBothWays(settings("localhost", backend, type, proxy(type, backend), "wrong"));
    }

    @ParameterizedTest
    @EnumSource
    void deadProxyNeverGoesDirect(ProxySettings.Type type) throws Exception {
        int backend = backend();
        ServerSocket closed = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        closed.close();
        failsBothWays(settings("localhost", backend, type, closed.getLocalPort(), "secret"));
    }

    @ParameterizedTest
    @EnumSource
    void halfFilledSectionIsRefused(ProxySettings.Type type) throws Exception {
        assertNull(read("outbound-proxy: {type: '', host: ''}").proxy());
        for (String broken : List.of(
                "outbound-proxy: socks5://127.0.0.1:1080",
                "outbound-proxy: {host: h, port: 1}",
                "outbound-proxy: {type: " + type + ", port: 1}",
                "outbound-proxy: {type: " + type + ", host: h}")) {
            assertThrows(IOException.class, () -> read(broken), broken);
        }
        String printed = read("outbound-proxy: {type: " + type + ", host: h, port: 1, username: u, password: pw123}")
                .proxy()
                .toString();
        assertFalse(printed.contains("pw123"), printed);
    }

    private void failsBothWays(BackendSettings settings) {
        HttpClient client = client(settings);
        BackendHttp http = new BackendHttp(client, settings);
        assertThrows(
                ExecutionException.class,
                () -> http.call(Action.GET_CHECK, "en", "{}").get(20, TimeUnit.SECONDS));
        assertThrows(
                ExecutionException.class,
                () -> open(client, settings, new CompletableFuture<>()).get(20, TimeUnit.SECONDS));
        assertEquals(0, reached.get());
    }

    private static BackendSettings read(String yaml) throws IOException {
        return BackendSettings.read(
                YamlConfigurationLoader.builder().buildAndLoadString("url: https://" + REMOTE + "\n" + yaml));
    }

    private static BackendSettings settings(
            String host, int port, ProxySettings.Type type, int proxy, String password) {
        return new BackendSettings(
                URI.create("https://" + host + ":" + port),
                KEY,
                new ProxySettings(type, "127.0.0.1", proxy, "user", password));
    }

    private HttpClient client(BackendSettings settings) {
        ProxyTunnel tunnel = new ProxyTunnel(settings, LoggerFactory.getLogger("test"));
        opened.add(tunnel);
        return HttpClient.newBuilder()
                .sslContext(tls)
                .connectTimeout(Duration.ofSeconds(10))
                .proxy(tunnel)
                .build();
    }

    private static CompletableFuture<WebSocket> open(
            HttpClient client, BackendSettings settings, CompletableFuture<String> message) {
        return client.newWebSocketBuilder().buildAsync(settings.socket(), new WebSocket.Listener() {
            @Override
            public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
                message.complete(data.toString());
                return null;
            }
        });
    }

    private interface Session {
        void serve(Socket socket) throws Exception;
    }

    private int listen(ServerSocket server, Session session) {
        opened.add(server);
        daemon(() -> {
            while (true) {
                Socket socket = server.accept();
                daemon(() -> session.serve(socket));
            }
        });
        return server.getLocalPort();
    }

    private static void daemon(Task task) {
        Thread thread = new Thread(() -> {
            try {
                task.run();
            } catch (Exception ignored) {
                // closed sockets at the end of a test
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private interface Task {
        void run() throws Exception;
    }

    private int backend() throws IOException {
        ServerSocket server = tls.getServerSocketFactory().createServerSocket(0, 50, InetAddress.getLoopbackAddress());
        return listen(server, socket -> {
            reached.incrementAndGet();
            InputStream in = socket.getInputStream();
            String head = ProxyHandshake.head(in);
            var key = Pattern.compile("(?i)Sec-WebSocket-Key: (\\S+)").matcher(head);
            if (key.find()) {
                byte[] accept = MessageDigest.getInstance("SHA-1")
                        .digest((key.group(1) + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes());
                write(
                        socket,
                        "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                                + "Sec-WebSocket-Accept: " + Base64.getEncoder().encodeToString(accept) + "\r\n\r\n");
                socket.getOutputStream().write(new byte[] {(byte) 0x81, 2, 'h', 'i'});
                in.read();
                return;
            }
            in.readNBytes(2);
            write(socket, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok");
        });
    }

    // accepts user/secret only and sends every name to the loopback backend
    private int proxy(ProxySettings.Type type, int backend) throws IOException {
        return listen(new ServerSocket(0, 50, InetAddress.getLoopbackAddress()), socket -> {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            if (type == ProxySettings.Type.HTTP) {
                String head = ProxyHandshake.head(in);
                assertFalse(head.contains(KEY) || head.contains("Bearer"), head);
                String login = Base64.getEncoder().encodeToString("user:secret".getBytes());
                if (!head.contains("Proxy-Authorization: Basic " + login + "\r\n")) {
                    write(socket, "HTTP/1.1 407 Proxy Authentication Required\r\n\r\n");
                    socket.close();
                    return;
                }
                asked.add(head.split(" ")[1]);
                write(socket, "HTTP/1.1 200 Connection established\r\n\r\n");
            } else {
                in.readNBytes(3);
                write(socket, "\5\2");
                in.readByte();
                String user = new String(in.readNBytes(in.readByte()));
                String password = new String(in.readNBytes(in.readByte()));
                boolean known = user.equals("user") && password.equals("secret");
                write(socket, known ? "\1\0" : "\1\1");
                if (!known) {
                    socket.close();
                    return;
                }
                byte[] request = in.readNBytes(4);
                assertEquals(3, request[3], "the name must arrive unresolved");
                String host = new String(in.readNBytes(in.readByte()), StandardCharsets.US_ASCII);
                asked.add(host + ":" + in.readUnsignedShort());
                socket.getOutputStream().write(new byte[] {5, 0, 0, 1, 127, 0, 0, 1, 0, 0});
            }
            Socket target = new Socket(InetAddress.getLoopbackAddress(), backend);
            daemon(() -> target.getInputStream().transferTo(socket.getOutputStream()));
            in.transferTo(target.getOutputStream());
            target.close();
        });
    }

    private static void write(Socket socket, String text) throws IOException {
        socket.getOutputStream().write(text.getBytes(StandardCharsets.US_ASCII));
    }
}
