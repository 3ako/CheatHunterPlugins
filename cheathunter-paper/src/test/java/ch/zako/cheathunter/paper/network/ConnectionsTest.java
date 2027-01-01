package ch.zako.cheathunter.paper.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;

class ConnectionsTest {
    private static final UUID ID = new UUID(0, 1);
    private static final InetSocketAddress ADDRESS = new InetSocketAddress("127.0.0.1", 5);

    private Connections connections = new Connections();
    private EmbeddedChannel channel = connect(ADDRESS);

    @Test
    void aKilledClientBreaksTheConnectionItself() {
        channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
        channel.close();
        assertTrue(connections.brokenByClient(ID));
    }

    @Test
    void aClientThatSendsABadPacketDoesSoToo() {
        channel.pipeline().fireExceptionCaught(new DecoderException("bad packet"));
        channel.close();
        assertTrue(connections.brokenByClient(ID));
    }

    @Test
    void anErrorOfAHandlerDoesNot() {
        channel.pipeline().fireExceptionCaught(new IllegalStateException("handler"));
        channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
        assertFalse(connections.brokenByClient(ID));
    }

    @Test
    void anErrorAfterTheServerHasClosedDoesNot() {
        channel.pipeline().close();
        channel.pipeline().fireExceptionCaught(new IOException("Broken pipe"));
        assertFalse(connections.brokenByClient(ID));
    }

    @Test
    void anUnknownPlayerDoesNot() {
        assertFalse(connections.brokenByClient(new UUID(0, 2)));
    }

    @Test
    void aRemovedDetectorLeavesTheConnection() {
        new BreakDetector(channel).remove();
        ((BreakDetector) channel.pipeline().get("cheathunter-quit")).remove();
        channel.runPendingTasks();
        assertNull(channel.pipeline().get("cheathunter-quit"));
        assertTrue(channel.isActive());
    }

    @Test
    void behindAProxyOnlyABadPacketIsOfTheClient() {
        behindProxy();
        channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
        assertFalse(connections.brokenByClient(ID), "the proxy crashed");
        behindProxy();
        channel.pipeline().fireExceptionCaught(new DecoderException("bad packet"));
        assertTrue(connections.brokenByClient(ID));
    }

    private void behindProxy() {
        connections = new Connections();
        connections.setBehindProxy(true);
        channel = connect(new InetSocketAddress("10.0.0.1", ADDRESS.getPort()));
    }

    // remote: the end of the connection, a proxy forwards another IP
    private EmbeddedChannel connect(SocketAddress remote) {
        EmbeddedChannel created = new EmbeddedChannel() {
            @Override
            protected SocketAddress remoteAddress0() {
                return remote;
            }
        };
        created.pipeline().addLast("packet_handler", new ChannelInboundHandlerAdapter() {
            @Override
            public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {}
        });
        connections.afterInitChannel(created);
        Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[] {Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getAddress" -> ADDRESS;
                    case "getUniqueId" -> ID;
                    default -> null;
                });
        connections.onJoin(new PlayerJoinEvent(player, Component.empty()));
        return created;
    }
}
