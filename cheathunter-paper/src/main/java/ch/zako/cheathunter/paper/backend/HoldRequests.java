package ch.zako.cheathunter.paper.backend;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.platform.GameServer;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HoldRequests implements Listener {
    private static final int AGAIN_SECONDS = 5;

    Plugin plugin;
    GameServer server;
    BackendApi api;
    Set<UUID> asked = new HashSet<>();

    // not the join: the proxy cannot be reached yet
    @EventHandler
    public void onChannel(PlayerRegisterChannelEvent event) {
        if (event.getChannel().equals(ProxyChannel.ID)) {
            ask(event.getPlayer());
        }
    }

    // who comes back at once is asked about anew
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        asked.remove(event.getPlayer().getUniqueId());
    }

    public void ask(Player player) {
        UUID id = player.getUniqueId();
        // a client can register the channel without end
        if (ProxyTransport.reachesProxy(player) && asked.add(id)) {
            server.later(AGAIN_SECONDS, () -> asked.remove(id));
            api.checksElsewhere(new PaperPlayer(plugin, player));
        }
    }
}
