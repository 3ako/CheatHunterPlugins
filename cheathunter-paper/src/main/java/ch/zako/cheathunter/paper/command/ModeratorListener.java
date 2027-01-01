package ch.zako.cheathunter.paper.command;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.command.ForbiddenModerators;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModeratorListener implements Listener {
    Plugin plugin;
    ForbiddenModerators moderators;

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        moderators.joined(event.getPlayer().getUniqueId());
    }

    // newer Paper versions do not run a command for a player without its permission
    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String command = event.getMessage().substring(1).split(" ", 2)[0];
        moderators.typed(new PaperPlayer(plugin, event.getPlayer()), command);
    }
}
