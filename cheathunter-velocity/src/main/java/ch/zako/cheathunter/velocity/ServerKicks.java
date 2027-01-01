package ch.zako.cheathunter.velocity;

import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.proxy.Player;
import jakarta.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;

// Velocity does not say who ended the connection: whatever no server did is a quit
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ServerKicks {
    Set<Player> kicked = ConcurrentHashMap.newKeySet();

    void kicked(KickedFromServerEvent event, @Nullable String holder) {
        if (event.getResult() instanceof KickedFromServerEvent.DisconnectPlayer && !isQuit(event, holder)) {
            kicked.add(event.getPlayer());
        }
    }

    // once for every player that is gone
    boolean quit(Player player) {
        return !kicked.remove(player);
    }

    // holder: the server that holds the player, it judges its own kicks. A player can make any other server kick them
    private static boolean isQuit(KickedFromServerEvent event, @Nullable String holder) {
        return holder != null
                && !holder.equals(event.getServer().getServerInfo().getName())
                && event.getServerKickReason()
                        .filter(reason -> !serverIsGone(reason))
                        .isPresent();
    }

    // Velocity gives its own reason for a server that has crashed
    private static boolean serverIsGone(Component reason) {
        if (reason instanceof TranslatableComponent text) {
            return text.key().startsWith("velocity.error.")
                    || text.key().equals("multiplayer.disconnect.server_shutdown");
        }
        return reason instanceof TextComponent text && text.content().equals("Server closed");
    }
}
