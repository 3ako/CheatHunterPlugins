package ch.zako.cheathunter.paper.platform;

import java.io.File;
import lombok.experimental.UtilityClass;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;

@UtilityClass
public class ProxyDetection {
    // the file is paper.yml before 1.19
    public boolean behindProxy(Server server) {
        return server.spigot().getSpigotConfig().getBoolean("settings.bungeecord")
                || enabled("config/paper-global.yml", "proxies.velocity.enabled")
                || enabled("paper.yml", "settings.velocity-support.enabled");
    }

    private boolean enabled(String file, String key) {
        return YamlConfiguration.loadConfiguration(new File(file)).getBoolean(key);
    }
}
