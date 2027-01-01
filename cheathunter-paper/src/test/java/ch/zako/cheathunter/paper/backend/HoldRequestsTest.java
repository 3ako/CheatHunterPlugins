package ch.zako.cheathunter.paper.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.server.platform.GameServer;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class HoldRequestsTest {
    private final List<Runnable> later = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private final Player player = (Player) Proxy.newProxyInstance(
            Player.class.getClassLoader(),
            new Class<?>[] {Player.class, CraftChannels.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getUniqueId" -> new UUID(0, 1);
                case "getName" -> "Alex";
                case "getListeningPluginChannels" -> Set.of(ProxyChannel.ID);
                case "addChannel" -> opened.add((String) arguments[0]);
                default -> null;
            });
    private int requests;

    public interface CraftChannels {
        void addChannel(String channel);
    }

    @Test
    void aClientDoesNotCloseTheChannelToTheProxy() {
        HoldRequests holds = new HoldRequests(null, null, null);
        holds.onUnregister(new PlayerUnregisterChannelEvent(player, "other:channel"));
        assertEquals(List.of(), opened);
        holds.onUnregister(new PlayerUnregisterChannelEvent(player, ProxyChannel.ID));
        assertEquals(List.of(ProxyChannel.ID), opened);
    }

    @Test
    void aClientDoesNotMakeTheServerAskWithoutEnd() {
        GameServer server = (GameServer) Proxy.newProxyInstance(
                GameServer.class.getClassLoader(), new Class<?>[] {GameServer.class}, (proxy, method, arguments) -> {
                    later.add((Runnable) arguments[1]);
                    return null;
                });
        BackendApi api = new BackendApi(
                (asker, action, body) -> {
                    requests++;
                    return CompletableFuture.completedFuture(new Reply(200, "{\"checks\":[]}"));
                },
                new EventBus());
        HoldRequests holds = new HoldRequests(null, server, api);
        PlayerRegisterChannelEvent registered = new PlayerRegisterChannelEvent(player, ProxyChannel.ID);

        holds.onChannel(registered);
        holds.onChannel(registered);
        assertEquals(1, requests);

        holds.onQuit(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        holds.onChannel(registered);
        assertEquals(2, requests);

        later.forEach(Runnable::run);
        holds.onChannel(registered);
        assertEquals(3, requests);
    }

    @Test
    void aProxyThatDoesNotAnswerIsInTheLogOnce() {
        List<String> warnings = new ArrayList<>();
        Logger logger = (Logger) Proxy.newProxyInstance(
                Logger.class.getClassLoader(), new Class<?>[] {Logger.class}, (proxy, method, arguments) -> {
                    warnings.add(method.getName());
                    return null;
                });
        GameServer server = (GameServer) Proxy.newProxyInstance(
                GameServer.class.getClassLoader(), new Class<?>[] {GameServer.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("logger")) {
                        return logger;
                    }
                    later.add((Runnable) arguments[1]);
                    return null;
                });
        boolean[] works = {false};
        BackendApi api = new BackendApi(
                (asker, action, body) -> works[0]
                        ? CompletableFuture.completedFuture(new Reply(200, "{\"checks\":[]}"))
                        : CompletableFuture.failedFuture(new IllegalStateException("no answer")),
                new EventBus());
        HoldRequests holds = new HoldRequests(null, server, api);

        for (boolean answer : new boolean[] {false, false, true, false}) {
            works[0] = answer;
            holds.ask(player);
            later.forEach(Runnable::run);
        }
        assertEquals(List.of("warn", "warn"), warnings);
    }
}
