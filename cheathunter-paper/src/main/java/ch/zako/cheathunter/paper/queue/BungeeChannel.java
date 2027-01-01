package ch.zako.cheathunter.paper.queue;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.server.platform.GameServer;
import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import jakarta.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

// a network whose proxy has no CheatHunter: the servers find each other through what every proxy understands
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BungeeChannel implements PluginMessageListener, Listener {
    public static final String ID = "BungeeCord";
    // the list with the new place is here by then
    private static final int LEFT_SECONDS = 3;

    Plugin plugin;
    GameServer server;
    BackendApi api;

    // false: a message could only come from a client
    boolean behindProxy;

    // empty: not known
    @NonFinal
    String name = "";

    @NonFinal
    List<HeldCheck> checks = List.of();

    public void connect(Player player, String server) {
        send(player, "Connect", server);
    }

    private void send(Player carrier, String... words) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        for (String word : words) {
            out.writeUTF(word);
        }
        carrier.sendPluginMessage(plugin, ID, out.toByteArray());
    }

    public void held(HoldUpdate update) {
        if (update.checks() == null) {
            return;
        }
        checks = update.checks();
        if (!checks.isEmpty()) {
            Bukkit.getOnlinePlayers().forEach(this::tellHere);
        }
    }

    // through any player
    public void askName() {
        if (!behindProxy || !name.isEmpty()) {
            return;
        }
        for (Player carrier : Bukkit.getOnlinePlayers()) {
            send(carrier, "GetServer");
            return;
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        tellHere(event.getPlayer());
        // the channel of the player is not open yet
        server.later(1, this::askName);
    }

    // a proxy joins the next server first: it tells the new place, and this one must not hide it
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID player = event.getPlayer().getUniqueId();
        String nick = event.getPlayer().getName();
        server.later(LEFT_SECONDS, () -> {
            if (server.player(player) == null) {
                of(player, nick).filter(check -> name.equals(check.server())).forEach(check -> place(check, null));
            }
        });
    }

    private void tellHere(Player player) {
        if (!name.isEmpty()) {
            of(player.getUniqueId(), player.getName())
                    .filter(check -> !name.equals(check.server()))
                    .forEach(check -> place(check, name));
        }
    }

    private void place(HeldCheck check, @Nullable String place) {
        api.place(check.checkId(), place).whenComplete((done, error) -> {
            if (error != null) {
                server.logger()
                        .debug(
                                "CheatHunter does not know where the player of {} is: {}",
                                check.checkId(),
                                error.toString());
            }
        });
    }

    private Stream<HeldCheck> of(UUID player, String nick) {
        return checks.stream().filter(check -> check.of(player, nick));
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        String received = serverName(data);
        if (behindProxy && received != null && name.isEmpty()) {
            name = received;
            Bukkit.getOnlinePlayers().forEach(this::tellHere);
        }
    }

    @Nullable private static String serverName(byte[] data) {
        try {
            ByteArrayDataInput in = ByteStreams.newDataInput(data);
            return in.readUTF().equals("GetServer") ? in.readUTF() : null;
        } catch (IllegalStateException e) {
            return null;
        }
    }
}
