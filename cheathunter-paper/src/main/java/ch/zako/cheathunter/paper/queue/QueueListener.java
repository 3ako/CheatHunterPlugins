package ch.zako.cheathunter.paper.queue;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.queue.ModeratorQueue;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class QueueListener implements Listener {
    Plugin plugin;
    ModeratorQueue queue;

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        queue.joined(new PaperPlayer(plugin, event.getPlayer()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        queue.left(new PaperPlayer(plugin, event.getPlayer()));
    }
}
