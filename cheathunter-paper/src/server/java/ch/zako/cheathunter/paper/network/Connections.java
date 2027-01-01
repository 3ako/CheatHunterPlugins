package ch.zako.cheathunter.paper.network;

import io.netty.channel.Channel;
import io.papermc.paper.network.ChannelInitializeListener;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import jakarta.annotation.Nullable;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.key.Key;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Connections implements ChannelInitializeListener, Listener {
    private static final Key KEY = Key.key("cheathunter", "quit");

    // a reload can change it
    @NonFinal
    @Setter
    boolean behindProxy;

    Map<SocketAddress, BreakDetector> open = new ConcurrentHashMap<>();
    // who came through another address, for example of a TCP proxy, is not here
    Map<UUID, BreakDetector> players = new HashMap<>();

    public void install() {
        ChannelInitializeListenerHolder.addListener(KEY, this);
    }

    public void uninstall() {
        ChannelInitializeListenerHolder.removeListener(KEY);
        open.values().forEach(BreakDetector::remove);
    }

    @Override
    public void afterInitChannel(Channel channel) {
        SocketAddress address = channel.remoteAddress();
        if (address == null) {
            return;
        }
        BreakDetector detector = new BreakDetector(channel);
        channel.pipeline().addBefore("packet_handler", "cheathunter-quit", detector);
        open.put(address, detector);
        channel.closeFuture().addListener(closed -> open.remove(address, detector));
    }

    // false: the server ended the connection, or it is not known who did
    public boolean brokenByClient(UUID player) {
        BreakDetector detector = players.get(player);
        return detector != null && detector.brokenByClient(behindProxy);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        SocketAddress address = event.getPlayer().getAddress();
        BreakDetector detector = address == null ? null : detector(address);
        if (detector != null) {
            players.put(event.getPlayer().getUniqueId(), detector);
        }
    }

    @Nullable private BreakDetector detector(SocketAddress address) {
        BreakDetector exact = open.get(address);
        if (exact != null || !behindProxy || !(address instanceof InetSocketAddress)) {
            return exact;
        }
        // forwarding replaces the IP of the proxy with the player's and keeps the port. Two proxies: maybe not unique
        int port = ((InetSocketAddress) address).getPort();
        List<BreakDetector> same = open.entrySet().stream()
                .filter(entry -> entry.getKey() instanceof InetSocketAddress
                        && ((InetSocketAddress) entry.getKey()).getPort() == port)
                .map(Map.Entry::getValue)
                .collect(Collectors.toList());
        return same.size() == 1 ? same.get(0) : null;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        players.remove(event.getPlayer().getUniqueId());
    }
}
