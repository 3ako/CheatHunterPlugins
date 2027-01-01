package ch.zako.cheathunter.core.config;

import jakarta.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.spongepowered.configurate.ConfigurationNode;

public record ProxySettings(Type type, String host, int port, String username, String password) {
    public enum Type {
        HTTP,
        SOCKS5
    }

    // null is a direct connection, so anything half filled in must throw instead
    @Nullable static ProxySettings read(ConfigurationNode node) throws IOException {
        if (node.raw() != null && !node.isMap()) {
            throw invalid("must be a section with type, host and port");
        }
        String type = node.node("type").getString("").strip().toUpperCase(Locale.ROOT);
        String host = node.node("host").getString("").strip();
        String username = node.node("username").getString("");
        String password = node.node("password").getString("");
        if (type.isEmpty() && host.isEmpty()) {
            return null;
        }
        int port = node.node("port").getInt();
        if (!type.equals("HTTP") && !type.equals("SOCKS5")) {
            throw invalid("type must be http or socks5");
        }
        if (host.isEmpty() || port < 1 || port > 65535) {
            throw invalid("needs a host and a port");
        }
        if (username.isEmpty() && !password.isEmpty()) {
            throw invalid("has a password but no username");
        }
        if (tooLong(username) || tooLong(password)) {
            throw invalid("username and password are limited to 255 bytes");
        }
        return new ProxySettings(Type.valueOf(type), host, port, username, password);
    }

    private static boolean tooLong(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length > 255;
    }

    private static IOException invalid(String problem) {
        return new IOException("outbound-proxy in " + YamlFiles.CONFIG + " " + problem);
    }

    @Override
    public String toString() {
        return type.name().toLowerCase(Locale.ROOT) + " proxy " + host + ":" + port;
    }
}
