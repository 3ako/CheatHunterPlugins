package ch.zako.cheathunter.core.config;

import jakarta.annotation.Nullable;
import java.io.IOException;
import java.net.URI;
import org.spongepowered.configurate.ConfigurationNode;

public record BackendSettings(URI url, String key, @Nullable ProxySettings proxy) {
    public static BackendSettings read(ConfigurationNode config) throws IOException {
        URI url = URI.create(config.node("url").getString("").strip());
        // the server key must never travel unencrypted
        if (!"https".equals(url.getScheme())) {
            throw new IOException("url in " + YamlFiles.CONFIG + " must start with https://");
        }
        String key = config.node("key").getString("").strip();
        // HttpClient puts a header value it refuses into the exception, and so into the log
        if (!key.chars().allMatch(c -> c > ' ' && c <= '~')) {
            throw new IOException("key in " + YamlFiles.CONFIG + " has a space or a character a key cannot have");
        }
        return new BackendSettings(url, key, ProxySettings.read(config.node("outbound-proxy")));
    }

    public URI socket() {
        return URI.create(url.toString().replaceFirst("^https", "wss")).resolve("/api/v1/ws");
    }

    public URI action(String name) {
        return url.resolve("/api/v1/" + name);
    }

    // without the key
    @Override
    public String toString() {
        return "CheatHunter at " + url;
    }
}
