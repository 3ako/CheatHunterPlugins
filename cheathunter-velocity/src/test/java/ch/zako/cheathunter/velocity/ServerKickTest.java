package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

class ServerKickTest {
    @Test
    void aKickByAServerThatDoesNotHoldThePlayerIsAQuit() {
        Component spam = Component.translatable("disconnect.spam");
        assertTrue(isQuit(spam, "a"));
        assertFalse(isQuit(spam, "lobby"));
        assertFalse(isQuit(spam, null));
    }

    @Test
    void aServerThatIsGoneMakesNobodyQuit() {
        assertFalse(isQuit(null, "a"));
        assertFalse(isQuit(Component.text("Server closed"), "a"));
        assertFalse(isQuit(Component.translatable("multiplayer.disconnect.server_shutdown"), "a"));
        assertFalse(isQuit(Component.translatable("velocity.error.internal-server-connection-error"), "a"));
    }

    private static boolean isQuit(Component reason, String holder) {
        RegisteredServer lobby =
                fake(RegisteredServer.class, new ServerInfo("lobby", InetSocketAddress.createUnresolved("lobby", 1)));
        return ServerKick.isQuit(
                new KickedFromServerEvent(
                        fake(Player.class, null),
                        lobby,
                        reason,
                        false,
                        KickedFromServerEvent.DisconnectPlayer.create(Component.empty())),
                holder);
    }

    private static <T> T fake(Class<T> type, Object answer) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> answer));
    }
}
