package ch.zako.cheathunter.paper.procedure;

import jakarta.annotation.Nullable;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

// combat plugins cancel teleports of a player in a fight
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OwnTeleports implements Listener {
    PaperHoldingPlace place;

    // between the first and the last handler
    @NonFinal
    @Nullable PlayerTeleportEvent current;

    @NonFinal
    @Nullable Location target;

    @EventHandler(priority = EventPriority.LOWEST)
    public void onStart(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (event.getCause() == TeleportCause.PLUGIN && to != null && place.moves(event.getPlayer(), to)) {
            current = event;
            target = to.clone();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnd(PlayerTeleportEvent event) {
        if (event == current) {
            event.setCancelled(false);
            event.setTo(target);
            current = null;
            target = null;
        }
    }
}
