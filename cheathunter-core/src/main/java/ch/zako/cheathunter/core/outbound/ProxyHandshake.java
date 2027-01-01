package ch.zako.cheathunter.core.outbound;

import ch.zako.cheathunter.core.config.ProxySettings;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import lombok.experimental.UtilityClass;

@UtilityClass
class ProxyHandshake {
    private final int MAX_HEAD = 8 * 1024;

    // the host goes to the proxy as a name, resolving it here would leak it to our DNS
    void open(Socket socket, ProxySettings proxy, String host, int port) throws IOException {
        if (proxy.type() == ProxySettings.Type.HTTP) {
            http(socket, proxy, host + ":" + port);
        } else {
            socks5(socket, proxy, host, port);
        }
    }

    // byte by byte: whatever follows the blank line belongs to the tunnel
    String head(InputStream in) throws IOException {
        StringBuilder head = new StringBuilder();
        while (head.indexOf("\r\n\r\n") < 0) {
            int next = in.read();
            if (next < 0 || head.length() >= MAX_HEAD) {
                throw new IOException("no complete HTTP header");
            }
            head.append((char) next);
        }
        return head.toString();
    }

    private void http(Socket socket, ProxySettings proxy, String target) throws IOException {
        String request = "CONNECT " + target + " HTTP/1.1\r\nHost: " + target + "\r\n";
        if (!proxy.username().isEmpty()) {
            byte[] login = (proxy.username() + ":" + proxy.password()).getBytes(StandardCharsets.UTF_8);
            request += "Proxy-Authorization: Basic " + Base64.getEncoder().encodeToString(login) + "\r\n";
        }
        socket.getOutputStream().write((request + "\r\n").getBytes(StandardCharsets.UTF_8));
        String status = head(socket.getInputStream()).lines().findFirst().orElse("");
        if (!status.matches("HTTP/1\\.[01] 2\\d\\d.*")) {
            throw new IOException("the proxy refused: " + status.replaceAll("\\p{C}", ""));
        }
    }

    private void socks5(Socket socket, ProxySettings proxy, String host, int port) throws IOException {
        OutputStream out = socket.getOutputStream();
        DataInputStream in = new DataInputStream(socket.getInputStream());
        int method = proxy.username().isEmpty() ? 0 : 2;
        out.write(new byte[] {5, 1, (byte) method});
        if (in.readUnsignedByte() != 5 || in.readUnsignedByte() != method) {
            throw new IOException("the proxy does not accept this kind of login");
        }
        if (method == 2) {
            ByteArrayOutputStream login = new ByteArrayOutputStream();
            login.write(1);
            field(login, proxy.username());
            field(login, proxy.password());
            out.write(login.toByteArray());
            in.readUnsignedByte();
            if (in.readUnsignedByte() != 0) {
                throw new IOException("the proxy rejected the username or password");
            }
        }
        ByteArrayOutputStream connect = new ByteArrayOutputStream();
        connect.write(new byte[] {5, 1, 0, 3});
        field(connect, host);
        connect.write(port >> 8);
        connect.write(port);
        out.write(connect.toByteArray());
        in.readUnsignedByte();
        int status = in.readUnsignedByte();
        if (status != 0) {
            throw new IOException("the proxy could not connect, SOCKS5 error " + status);
        }
        in.readUnsignedByte();
        int length = switch (in.readUnsignedByte()) {
            case 1 -> 4;
            case 4 -> 16;
            default -> in.readUnsignedByte();
        };
        in.readFully(new byte[length + 2]);
    }

    private void field(ByteArrayOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.write(bytes.length);
        out.write(bytes);
    }
}
