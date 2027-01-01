package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.proxy.ProxyChannel;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class GameServers {
    static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(ProxyChannel.ID);

    ProxyServer proxy;

    // lost if nobody is on that server
    void send(String server, Record message) {
        proxy.getServer(server).ifPresent(found -> found.sendPluginMessage(CHANNEL, ProxyChannel.encode(message)));
    }

    void sendAll(Record message) {
        byte[] data = ProxyChannel.encode(message);
        proxy.getAllServers().forEach(server -> server.sendPluginMessage(CHANNEL, data));
    }

    // false: no such server here
    boolean connect(Player player, String server) {
        Optional<RegisteredServer> target = proxy.getServer(server);
        target.ifPresent(found -> player.createConnectionRequest(found).fireAndForget());
        return target.isPresent();
    }
}
