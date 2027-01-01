package ch.zako.cheathunter.paper.procedure;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.procedure.Procedure;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheckChatListener implements Listener {
    Plugin plugin;
    GameServer server;
    Procedure procedure;

    // also when a mute has already cancelled it
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!procedure.checks(player.getUniqueId()) || player.hasPermission(Procedure.PERMISSION)) {
            return;
        }
        event.setCancelled(true);
        String text = event.getMessage();
        server.run(() -> procedure.chat(new PaperPlayer(plugin, player), text));
    }
}
