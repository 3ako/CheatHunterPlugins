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
import lombok.experimental.NonFinal;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HoldRequests implements Listener {
    private static final int AGAIN_SECONDS = 5;

    Plugin plugin;
    GameServer server;
    BackendApi api;
    Set<UUID> asked = new HashSet<>();

    @NonFinal
    volatile boolean failing;

    // not the join: the proxy cannot be reached yet
    @EventHandler
    public void onChannel(PlayerRegisterChannelEvent event) {
        if (event.getChannel().equals(ProxyChannel.ID)) {
            ask(event.getPlayer());
        }
    }

    // the proxy opened the channel, a client must not close it
    @EventHandler
    public void onUnregister(PlayerUnregisterChannelEvent event) {
        if (!event.getChannel().equals(ProxyChannel.ID)) {
            return;
        }
        Player player = event.getPlayer();
        try {
            player.getClass().getMethod("addChannel", String.class).invoke(player, ProxyChannel.ID);
        } catch (ReflectiveOperationException e) {
            server.logger().warn("Cannot open the channel to the proxy for {}", player.getName(), e);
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
            api.hold(new PaperPlayer(plugin, player)).whenComplete((done, error) -> {
                // once until it works: without the plugin on the proxy a client can cause it again and again
                if (error != null && !failing) {
                    server.logger()
                            .warn(
                                    "The proxy did not answer, a check of {} would not be known here: {}",
                                    player.getName(),
                                    error.toString());
                }
                failing = error != null;
            });
        }
    }
}
