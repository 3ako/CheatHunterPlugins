package ch.zako.cheathunter.paper.check;

import ch.zako.cheathunter.core.check.ActiveChecks;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import java.lang.reflect.Method;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PlayerListener implements Listener {
    Plugin plugin;
    ActiveChecks checks;
    Method addChannel;

    public PlayerListener(Plugin plugin, ActiveChecks checks) throws ReflectiveOperationException {
        this.plugin = plugin;
        this.checks = checks;
        String craftBukkit = Bukkit.getServer().getClass().getPackageName();
        addChannel = Class.forName(craftBukkit + ".entity.CraftPlayer").getMethod("addChannel", String.class);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        checks.offline(new PaperPlayer(plugin, event.getPlayer()));
    }

    // a client may close the channel itself
    @EventHandler
    public void onUnregister(PlayerUnregisterChannelEvent event) {
        if (event.getChannel().equals(PaperPlayer.CHANNEL)) {
            open(event.getPlayer());
        }
    }

    // Bukkit silently drops messages on a channel the game did not announce; main thread only
    public void join(Player player) {
        if (open(player)) {
            checks.online(new PaperPlayer(plugin, player));
        }
    }

    private boolean open(Player player) {
        try {
            addChannel.invoke(player, PaperPlayer.CHANNEL);
            return true;
        } catch (ReflectiveOperationException e) {
            plugin.getSLF4JLogger().warn("Cannot open the channel to {}", player.getName(), e);
            return false;
        }
    }
}
