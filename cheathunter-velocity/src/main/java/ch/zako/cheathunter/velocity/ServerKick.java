package ch.zako.cheathunter.velocity;

import com.velocitypowered.api.event.player.KickedFromServerEvent;
import jakarta.annotation.Nullable;
import lombok.experimental.UtilityClass;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;

@UtilityClass
class ServerKick {
    // holder: the server that holds the player, it judges its own kicks. A player can make any other server kick them
    boolean isQuit(KickedFromServerEvent event, @Nullable String holder) {
        return holder != null
                && !holder.equals(event.getServer().getServerInfo().getName())
                && event.getServerKickReason()
                        .filter(reason -> !serverIsGone(reason))
                        .isPresent();
    }

    // Velocity gives its own reason for a server that has crashed
    private boolean serverIsGone(Component reason) {
        if (reason instanceof TranslatableComponent text) {
            return text.key().startsWith("velocity.error.")
                    || text.key().equals("multiplayer.disconnect.server_shutdown");
        }
        return reason instanceof TextComponent text && text.content().equals("Server closed");
    }
}
