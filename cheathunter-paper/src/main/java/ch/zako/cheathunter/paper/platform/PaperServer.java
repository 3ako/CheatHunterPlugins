package ch.zako.cheathunter.paper.platform;

import ch.zako.cheathunter.server.platform.Bar;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;

public record PaperServer(Plugin plugin) implements GameServer {
    private static final long TICKS = 20;

    @Override
    public Logger logger() {
        return plugin.getSLF4JLogger();
    }

    @Override
    @Nullable public ServerPlayer player(UUID id) {
        return wrap(Bukkit.getPlayer(id));
    }

    @Override
    @Nullable public ServerPlayer player(String nick) {
        return wrap(Bukkit.getPlayerExact(nick));
    }

    @Nullable private ServerPlayer wrap(@Nullable Player player) {
        return player == null ? null : new PaperPlayer(plugin, player);
    }

    @Override
    public List<ServerPlayer> players() {
        return Bukkit.getOnlinePlayers().stream().map(this::wrap).toList();
    }

    @Override
    public CompletableFuture<Boolean> banned(UUID id) {
        boolean banned = Bukkit.getOfflinePlayer(id).isBanned();
        return banned || !Bukkit.getPluginManager().isPluginEnabled("LiteBans")
                ? CompletableFuture.completedFuture(banned)
                : LiteBansList.banned(plugin, id);
    }

    @Override
    public boolean addressBanned(ServerPlayer player) {
        InetSocketAddress address = player.address();
        return address != null
                && address.getAddress() != null
                && Bukkit.getIPBans().contains(address.getAddress().getHostAddress());
    }

    @Override
    public Sender console() {
        return new PaperSender(Bukkit.getConsoleSender());
    }

    @Override
    public boolean runConsoleCommand(String command) {
        return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    @Override
    public Bar createBar() {
        return new PaperBar();
    }

    @Override
    public void run(Runnable task) {
        Bukkit.getScheduler().runTask(plugin, task);
    }

    @Override
    public void later(int seconds, Runnable task) {
        Bukkit.getScheduler().runTaskLater(plugin, task, seconds * TICKS);
    }

    @Override
    public void repeat(int seconds, Runnable task) {
        Bukkit.getScheduler().runTaskTimer(plugin, task, seconds * TICKS, seconds * TICKS);
    }
}
