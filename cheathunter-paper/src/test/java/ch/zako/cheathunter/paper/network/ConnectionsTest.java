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
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;

class ConnectionsTest {
    private static final UUID ID = new UUID(0, 1);
    private static final InetSocketAddress ADDRESS = new InetSocketAddress("127.0.0.1", 5);
    // it forwards another IP
    private static final InetSocketAddress PROXY = new InetSocketAddress("10.0.0.1", ADDRESS.getPort());

    private final Connections connections = new Connections();
    private EmbeddedChannel channel = connect();

    @Test
    void theProxyIsGone() {
        channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
        channel.close();
        assertTrue(connections.lostToProxy(ID));
    }

    @Test
    void anErrorHereEndsTheConnection() {
        for (Exception error : List.of(new DecoderException("bad packet"), new IllegalStateException("handler"))) {
            channel = connect();
            channel.pipeline().fireExceptionCaught(error);
            channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
            assertFalse(connections.lostToProxy(ID));
        }
    }

    @Test
    void anErrorAfterTheServerHasClosedIsNotOfTheProxy() {
        channel.pipeline().close();
        channel.pipeline().fireExceptionCaught(new IOException("Broken pipe"));
        assertFalse(connections.lostToProxy(ID));
    }

    @Test
    void theProxyTellsAboutAnUnknownPlayer() {
        assertTrue(connections.lostToProxy(new UUID(0, 2)));
    }

    @Test
    void aRemovedDetectorLeavesTheConnection() {
        new BreakDetector(channel).remove();
        ((BreakDetector) channel.pipeline().get("cheathunter-quit")).remove();
        channel.runPendingTasks();
        assertNull(channel.pipeline().get("cheathunter-quit"));
        assertTrue(channel.isActive());
    }

    private EmbeddedChannel connect() {
        EmbeddedChannel created = new EmbeddedChannel() {
            @Override
            protected SocketAddress remoteAddress0() {
                return PROXY;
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
