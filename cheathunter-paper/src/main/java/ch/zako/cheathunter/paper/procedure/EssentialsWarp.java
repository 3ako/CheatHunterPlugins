package ch.zako.cheathunter.paper.procedure;

import jakarta.annotation.Nullable;
import java.lang.reflect.InvocationTargetException;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

// reflection: Essentials is optional and not a build dependency
@UtilityClass
class EssentialsWarp {
    @Nullable Location find(Plugin plugin, String name) {
        Plugin essentials = Bukkit.getPluginManager().getPlugin("Essentials");
        if (essentials == null || !essentials.isEnabled()) {
            plugin.getSLF4JLogger().warn("Essentials is not enabled, no warp {}", name);
            return null;
        }
        try {
            Object warps = essentials.getClass().getMethod("getWarps").invoke(essentials);
            return (Location)
                    warps.getClass().getMethod("getWarp", String.class).invoke(warps, name);
        } catch (InvocationTargetException e) {
            plugin.getSLF4JLogger()
                    .warn(
                            "Essentials did not give warp {}: {}",
                            name,
                            ChatColor.stripColor(e.getCause().toString()));
        } catch (ReflectiveOperationException e) {
            plugin.getSLF4JLogger().warn("This version of Essentials is not supported, no warp {}", name, e);
        }
        return null;
    }
}
