package ch.zako.cheathunter.core.config;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;

@UtilityClass
public class PluginVersion {
    public final String CURRENT = read();

    @SneakyThrows
    private String read() {
        try (InputStream in = YamlFiles.bundled("cheathunter-version.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        }
    }
}
