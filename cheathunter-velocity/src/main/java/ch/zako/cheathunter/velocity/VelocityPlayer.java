package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.check.OnlinePlayer;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import jakarta.annotation.Nullable;
import java.net.InetSocketAddress;
import java.util.UUID;

record VelocityPlayer(Player player) implements OnlinePlayer {
    private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(OnlinePlayer.CHANNEL);

    @Override
    public UUID id() {
        return player.getUniqueId();
    }

    @Override
    public String nick() {
        return player.getUsername();
    }

    @Override
    @Nullable public String server() {
        return player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName())
                .orElse(null);
    }

    @Override
    public InetSocketAddress address() {
        return player.getRemoteAddress();
    }

    @Override
    public void sendJunk(byte[] junk) {
        player.sendPluginMessage(CHANNEL, junk);
    }
}
