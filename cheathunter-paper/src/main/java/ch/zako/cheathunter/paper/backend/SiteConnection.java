package ch.zako.cheathunter.paper.backend;

import ch.zako.cheathunter.core.CheatHunter;
import ch.zako.cheathunter.core.backend.Transport;
import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.config.YamlFiles;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.paper.check.PlayerListener;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.config.Settings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.procedure.Procedure;
import jakarta.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SiteConnection {
    Plugin plugin;
    GameServer server;

    // null: through the proxy or without a key
    @NonFinal
    @Nullable CheatHunter cheatHunter;

    public Transport throughProxy(
            Settings settings, Procedure procedure, Consumer<QueueUpdate> onQueue, boolean behindProxy) {
        // without a proxy the channel would belong to the clients
        if (!behindProxy) {
            plugin.getSLF4JLogger()
                    .warn(
                            "mode is proxy in {}, but this server does not accept a proxy, CheatHunter is off. Turn on player information forwarding, or set mode: standalone",
                            YamlFiles.CONFIG);
            return (moderator, action, body) ->
                    CompletableFuture.failedFuture(new IllegalStateException("not behind a proxy"));
        }
        ProxyTransport transport = new ProxyTransport(plugin, settings.language(), procedure, onQueue);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, ProxyChannel.ID);
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, ProxyChannel.ID, transport);
        return transport;
    }

    public Transport direct(
            Settings settings, Procedure procedure, Consumer<HoldUpdate> onHeld, Consumer<QueueUpdate> onQueue) {
        BackendSettings backend = settings.backend();
        if (backend.key().isEmpty()) {
            plugin.getSLF4JLogger().warn("No server key in {}, CheatHunter is off", YamlFiles.CONFIG);
            return (moderator, action, body) ->
                    CompletableFuture.failedFuture(new IllegalStateException("no server key"));
        }
        cheatHunter = new CheatHunter(
                backend,
                plugin.getSLF4JLogger(),
                player -> server.run(() -> procedure.clientStarted(player.id())),
                update -> server.run(() -> onHeld.accept(update)),
                update -> server.run(() -> onQueue.accept(update)));
        try {
            PlayerListener listener = new PlayerListener(plugin, cheatHunter.checks());
            plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, PaperPlayer.CHANNEL);
            plugin.getServer().getOnlinePlayers().forEach(listener::join);
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        } catch (ReflectiveOperationException e) {
            plugin.getSLF4JLogger()
                    .warn("This server version is not supported, the channel cheathunter:bind is off", e);
        }
        return (moderator, action, body) -> cheatHunter.call(moderator, action, settings.language(), body);
    }

    public void stop() {
        if (cheatHunter != null) {
            cheatHunter.stop();
            cheatHunter = null;
        }
    }
}
