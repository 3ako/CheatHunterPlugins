package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

class RequestHandlerTest {
    private static final UUID CHECK = new UUID(0, 1);

    private final List<Component> received = new ArrayList<>();
    private final List<String> forwarded = new ArrayList<>();
    private final Player moderator = player("Mod", "a");
    private final Player steve = player("Steve", "b");
    private final ProxyServer proxy = fake(
            ProxyServer.class,
            Map.of(
                    "getAllPlayers", arguments -> List.of(moderator, steve),
                    "getPlayer",
                            arguments ->
                                    arguments[0].equals(steve.getUniqueId()) ? Optional.of(steve) : Optional.empty()));
    private final HoldRelay relay = new HoldRelay(proxy, (check, server) -> CompletableFuture.completedFuture(null));
    private Reply reply;
    private RequestHandler handler;

    @BeforeEach
    void start(@TempDir Path directory) {
        ProxyTexts texts = new ProxyTexts(directory, () -> "en");
        handler = new RequestHandler(() -> null, relay, new GameServers(proxy), texts, NOPLogger.NOP_LOGGER) {
            @Override
            CompletableFuture<Reply> send(ServerConnection server, ProxyChannel.Request request) {
                forwarded.add(request.body());
                return CompletableFuture.completedFuture(reply);
            }
        };
    }

    @Test
    void theLinkAndTheCodeGoToTheModeratorOnly() {
        reply = new Reply(200, "{\"url\":\"https://localhost/SECRET\"}");
        assertFalse(ask(moderator, "a", Action.ADD_MEMBER, "{}").body().contains("SECRET"));
        reply = new Reply(200, "{\"code\":\"SECRET\"}");
        assertFalse(ask(moderator, "a", Action.LOGIN_MEMBER, "{}").body().contains("SECRET"));

        assertEquals(
                ClickEvent.openUrl("https://localhost/SECRET"), received.get(0).clickEvent());
        assertTrue(received.get(1).toString().contains("SECRET"));
        assertFalse(received.get(1).toString().contains("<code>"));
    }

    @Test
    void aRefusalAndALinkedAccountPassThrough() {
        reply = new Reply(200, "{}");
        assertEquals(reply, ask(moderator, "a", Action.ADD_MEMBER, "{}"));
        reply = new Reply(403, "{}");
        assertEquals(reply, ask(moderator, "a", Action.LOGIN_MEMBER, "{}"));
        assertEquals(List.of(), received);
    }

    @Test
    void aServerChecksOnlyItsOwnPlayers() {
        reply = new Reply(200, "{\"checkId\":\"" + CHECK + "\"}");
        String body = "{\"playerNick\":\"Other\",\"playerUuid\":\"" + steve.getUniqueId() + "\",\"moderatorId\":\""
                + moderator.getUniqueId() + "\"}";
        assertEquals(403, ask(moderator, "a", Action.CREATE_CHECK, body).status());
        assertEquals(List.of(), forwarded);

        assertEquals(200, ask(moderator, "b", Action.CREATE_CHECK, body).status());
        assertTrue(forwarded.get(0).contains("\"playerNick\":\"Steve\""), forwarded.get(0));
        assertTrue(relay.foreign(CHECK, "a"));
        assertFalse(relay.foreign(CHECK, "b"));
    }

    @Test
    void aCheckOfAnotherServerIsNotCancelled() {
        relay.created(CHECK, "b");
        reply = new Reply(200, "{}");
        String body = "{\"checkId\":\"" + CHECK + "\"}";
        assertEquals(403, ask(moderator, "a", Action.CANCEL_CHECK, body).status());
        assertEquals(403, ask(moderator, "a", Action.ASK_FOR_MODERATOR, body).status());
        assertEquals(200, ask(moderator, "b", Action.CANCEL_CHECK, body).status());
    }

    @Test
    void aServerHearsOnlyAboutTheCheckItNames() {
        relay.created(CHECK, "b");
        assertFalse(ask(moderator, "a", Action.HOLD_PLAYER, "{}").body().contains(CHECK.toString()));
        String body = "{\"checkId\":\"" + CHECK + "\"}";
        assertTrue(ask(moderator, "a", Action.HOLD_PLAYER, body).body().contains(CHECK.toString()));
        assertFalse(ask(moderator, "b", Action.HOLD_PLAYER, body).body().contains(CHECK.toString()));
    }

    private Reply ask(Player carrier, String server, Action action, String body) {
        ServerConnection connection = fake(
                ServerConnection.class,
                Map.of("getPlayer", arguments -> carrier, "getServerInfo", arguments -> info(server)));
        return handler.handle(connection, new ProxyChannel.Request(new UUID(1, 2), action, "en", body))
                .join();
    }

    private static ServerInfo info(String server) {
        return new ServerInfo(server, InetSocketAddress.createUnresolved(server, 1));
    }

    private Player player(String nick, String server) {
        ServerConnection connection = fake(ServerConnection.class, Map.of("getServerInfo", arguments -> info(server)));
        return fake(
                Player.class,
                Map.of(
                        "getUsername", arguments -> nick,
                        "getUniqueId", arguments -> UUID.nameUUIDFromBytes(nick.getBytes()),
                        "getCurrentServer", arguments -> Optional.of(connection),
                        "sendMessage", arguments -> received.add((Component) arguments[0])));
    }

    private static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> methods) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> methods.get(method.getName()).apply(arguments)));
    }
}
