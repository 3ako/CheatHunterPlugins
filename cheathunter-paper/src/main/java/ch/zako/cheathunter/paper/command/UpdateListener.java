package ch.zako.cheathunter.paper.command;

import ch.zako.cheathunter.server.command.UpdateNotice;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateListener implements Listener {
    UpdateNotice notice;

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        notice.joined(event.getPlayer().getUniqueId());
    }
}
