package ch.zako.cheathunter.paper.platform;

import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.net.InetSocketAddress;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public record PaperPlayer(Plugin plugin, Player player) implements ServerPlayer {
    @Override
    public UUID id() {
        return player.getUniqueId();
    }

    @Override
    public String nick() {
        return player.getName();
    }

    @Override
    @Nullable public String server() {
        return null;
    }

    @Override
    @Nullable public InetSocketAddress address() {
        return player.getAddress();
    }

    @Override
    public void sendJunk(byte[] junk) {
        player.sendPluginMessage(plugin, CHANNEL, junk);
    }

    @Override
    public boolean hasPermission(String permission) {
        return player.hasPermission(permission);
    }

    @Override
    public void send(Component message) {
        PaperText.send(player, message);
    }

    @Override
    public void title(Component title, Component subtitle) {
        player.sendTitle(PaperText.legacy(title), PaperText.legacy(subtitle), 10, 100, 20);
    }

    @Override
    public void countdownTitle(Component title, Component subtitle) {
        player.sendTitle(PaperText.legacy(title), PaperText.legacy(subtitle), 0, 30, 0);
    }

    @Override
    public void clearTitle() {
        player.resetTitle();
    }

    @Override
    public void updateCommands() {
        player.updateCommands();
    }

    @Override
    public void leaveVehicleAndInventory() {
        player.leaveVehicle();
        player.closeInventory();
    }

    @Override
    public void teleport(ServerPlayer target) {
        player.teleportAsync(((PaperPlayer) target).player.getLocation());
    }
}
