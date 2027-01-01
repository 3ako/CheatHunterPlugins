package ch.zako.cheathunter.core.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.experimental.UtilityClass;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.loader.ParsingException;
import org.spongepowered.configurate.serialize.ScalarSerializer;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

@UtilityClass
public class YamlFiles {
    public final String CONFIG = "config.yml";

    public void extract(Path directory, String name) throws IOException {
        Path file = directory.resolve(name);
        if (Files.exists(file)) {
            return;
        }
        Files.createDirectories(file.getParent());
        try (InputStream in = bundled(name)) {
            Files.copy(in, file);
        }
    }

    public ConfigurationNode read(Path directory, String name, ScalarSerializer<?>... serializers) throws IOException {
        extract(directory, name);
        ConfigurationNode defaults = YamlConfigurationLoader.builder()
                .source(() -> new BufferedReader(new InputStreamReader(bundled(name), StandardCharsets.UTF_8)))
                .build()
                .load();
        YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                .path(directory.resolve(name))
                .defaultOptions(options -> options.serializers(types -> {
                    for (ScalarSerializer<?> serializer : serializers) {
                        types.registerExact(serializer);
                    }
                }))
                .build();
        try {
            ConfigurationNode config = loader.load();
            matchDefaults(config, defaults, name);
            return config.mergeFrom(defaults);
        } catch (ParsingException e) {
            // without the cause: it quotes the line, which may hold the server key
            throw new IOException(name + " is not valid YAML, see line " + e.line());
        }
    }

    private void matchDefaults(ConfigurationNode config, ConfigurationNode defaults, String name) throws IOException {
        for (ConfigurationNode node : config.childrenMap().values()) {
            ConfigurationNode standard = defaults.node(node.key());
            if (standard.virtual()) {
                continue;
            }
            if (node.isMap() != standard.isMap() || node.isList() && !standard.isList()) {
                throw new IOException(name + ": " + node.key() + " must be "
                        + (standard.isMap() ? "a section" : standard.isList() ? "a list" : "a single value"));
            }
            if (node.isMap()) {
                matchDefaults(node, standard, name);
            } else if (node.isList() && node.empty()) {
                // mergeFrom takes an empty list for a missing one and puts the default back
                standard.raw(null);
            }
        }
    }

    InputStream bundled(String name) throws IOException {
        URL resource = YamlFiles.class.getResource("/" + name);
        if (resource == null) {
            throw new IOException("No " + name + " in the plugin, check language in " + CONFIG);
        }
        // the JVM-wide jar cache outlives the plugin: after the jar is replaced it reads the new file by old offsets
        URLConnection connection = resource.openConnection();
        connection.setUseCaches(false);
        return connection.getInputStream();
    }
}
