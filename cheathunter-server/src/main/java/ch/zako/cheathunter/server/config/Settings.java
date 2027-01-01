package ch.zako.cheathunter.server.config;

import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.config.YamlFiles;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.spongepowered.configurate.ConfigurationNode;

public record Settings(
        Mode mode,
        String language,
        boolean apiOnly,
        boolean checkUpdates,
        List<String> commands,
        BackendSettings backend,
        ProcedureSettings procedure,
        CheckLogSettings checkLog) {
    public enum Mode {
        PROXY,
        STANDALONE
    }

    public static Settings load(Path directory) throws IOException {
        ConfigurationNode config = YamlFiles.read(directory, YamlFiles.CONFIG);
        List<String> commands = config.node("commands").getList(String.class, List.of());
        if (commands.isEmpty()) {
            throw new IOException("commands in " + YamlFiles.CONFIG + " must have at least one name");
        }
        return new Settings(
                config.node("mode").require(Mode.class),
                config.node("language").getString("").strip(),
                config.node("api-only").require(Boolean.class),
                config.node("check-updates").require(Boolean.class),
                commands,
                BackendSettings.read(config),
                config.node("procedure").require(ProcedureSettings.class),
                config.node("check-log").require(CheckLogSettings.class));
    }
}
