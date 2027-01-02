package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

class HoldRelayTest {
    private static final HeldCheck STEVE = check(1, "steve");
    private static final HeldCheck ALEX = check(2, "Alex");

    private final List<String> sent = new ArrayList<>();
    private final List<String> places = new ArrayList<>();
    private final Map<String, String> current = new HashMap<>(Map.of("Steve", "a", "Alex", "a"));
    private CompletableFuture<Void> answer = CompletableFuture.completedFuture(null);
    private final Player steve = player("Steve");
    private final Player alex = player("Alex");
    private final ProxyServer proxy = fake(
            ProxyServer.class,
            Map.of(
                    "getAllPlayers", arguments -> List.of(steve, alex),
                    "getServer", arguments -> Optional.of(server((String) arguments[0])),
                    "getAllServers", arguments -> List.of(server("a"), server("b"))));
    private final HoldRelay relay = new HoldRelay(proxy, (check, server) -> {
        places.add(check.getLeastSignificantBits() + " " + server);
        return answer;
    });

    @Test
    void aServerGetsTheChecksOfItsPlayersWhenTheyChange() {
        claim(steve, "a");
        claim(alex, "a");
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        assertEquals(List.of("Steve UP [1]", "Alex UP []"), take());
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        assertEquals(List.of(), take());
        relay.accept(HoldUpdate.list(List.of(STEVE, ALEX)));
        assertEquals(List.of("Alex UP [2]"), take());
    }

    @Test
    void aServerHearsThatTheClientIsAwayAndBack() {
        claim(steve, "a");
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        take();
        relay.accept(HoldUpdate.list(List.of(away())));
        assertEquals(List.of("Steve UP [1]"), take());
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        assertEquals(List.of("Steve UP [1]"), take());
    }

    @Test
    void theNextServerGetsThemAndTheLastOneLetsGo() {
        heldOnA();
        assertFalse(relay.foreign(STEVE.checkId(), "a"));
        claim(steve, "b");
        assertEquals(List.of("a UP null", "Steve UP [1] arrived"), take());
        assertTrue(relay.foreign(STEVE.checkId(), "a"));
        assertFalse(relay.foreign(STEVE.checkId(), "b"));
    }

    @Test
    void aServerThatDoesNotAskHoldsNobody() {
        heldOnA();
        current.put("Steve", "lobby");
        relay.accept(HoldUpdate.list(List.of(STEVE, ALEX)));
        assertEquals(List.of(), take());
        claim(alex, "a");
        take();

        claim(steve, "a");
        assertEquals(List.of("Steve UP [1]"), take());
    }

    @Test
    void aCheckReleasedElsewhereIsOldNewsOnTheReturn() {
        heldOnA();
        claim(steve, "b");
        relay.accept(HoldUpdate.list(List.of()));
        take();
        claim(steve, "a");
        assertEquals(List.of("Steve UP [] arrived"), take());
    }

    @Test
    void theHolderIsKnownAfterThePlayerHasLeftTheNetwork() {
        heldOnA();
        relay.left(steve, false);
        assertTrue(relay.foreign(STEVE.checkId(), "b"));
        take();
        claim(steve, "b");
        assertEquals(List.of("a UP null", "Steve UP [1] arrived"), take());
        relay.accept(HoldUpdate.list(List.of()));
        assertFalse(relay.foreign(STEVE.checkId(), "a"));
    }

    @Test
    void theServersLearnAboutALostLink() {
        heldOnA();
        relay.accept(HoldUpdate.link(HoldUpdate.Link.DOWN));
        relay.accept(HoldUpdate.link(HoldUpdate.Link.DOWN));
        assertEquals(List.of("a DOWN null", "b DOWN null"), take());
        claim(steve, "a");
        assertEquals(List.of("Steve DOWN [1]"), take());
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        assertEquals(List.of("Steve UP [1]"), take());
        relay.accept(HoldUpdate.link(HoldUpdate.Link.REFUSED));
        assertEquals(List.of("Steve REFUSED null"), take());
    }

    @Test
    void whoComesBackAfterTheKeyWasTakenAwayIsLetGo() {
        relay.noKey();
        claim(steve, "a");
        assertEquals(List.of("Steve REFUSED null"), take());
    }

    @Test
    void aReleasedPlayerIsNotHeldByTheNextServer() {
        heldOnA();
        relay.released(STEVE.checkId(), "a");
        claim(steve, "b");
        assertEquals(List.of("Steve UP [] arrived"), take());

        relay.created(STEVE.checkId(), "a");
        claim(steve, "b");
        assertEquals("Steve UP [1]", take().get(1).replace(" arrived", ""));
    }

    @Test
    void theHolderHearsOfAQuitUntilItReleasesTheCheck() {
        heldOnA();
        current.put("Steve", "lobby");
        relay.left(steve, true);
        assertEquals(List.of("a UP null left"), take());
        // nobody was on it to bring the word
        claim(alex, "b");
        assertEquals(List.of("Alex UP []"), take());
        claim(alex, "a");
        assertEquals(List.of("Alex UP [] arrived", "a UP null left"), take());
        relay.released(STEVE.checkId(), "a");
        claim(alex, "a");
        claim(steve, "b");
        assertEquals(
                List.of("Alex UP []", "Steve UP []"),
                take().stream()
                        .map(line -> line.replace(" arrived", ""))
                        .filter(line -> !line.startsWith("a UP null"))
                        .toList());
    }

    @Test
    void aQuitReachesTheServerThePlayerComesBackTo() {
        heldOnA();
        relay.left(steve, true);
        take();
        claim(steve, "b");
        assertEquals(List.of("a UP null", "Steve UP [1] arrived left"), take());
        claim(steve, "b");
        assertEquals(List.of("Steve UP [1]"), take());
    }

    @Test
    void aQuitIsToldBeforeTheSiteHasAnswered() {
        claim(steve, "a");
        relay.left(steve, true);
        assertEquals(List.of("a UP null left"), take());
    }

    @Test
    void aKickIsNoQuit() {
        heldOnA();
        relay.left(steve, false);
        assertEquals(List.of(), take());
        claim(steve, "a");
        assertEquals(List.of("Steve UP [1]"), take());
    }

    @Test
    void aQuitBeforeTheListNamesTheCheckIsRemembered() {
        claim(steve, "a");
        relay.accept(HoldUpdate.list(List.of()));
        take();
        relay.left(steve, true);
        assertEquals(List.of("a UP null left"), take());
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        take();
        claim(steve, "b");
        assertEquals(List.of("Steve UP [1] left"), take());
    }

    @Test
    void theQueueGoesToServersThatHoldPlayers() {
        claim(steve, "a");
        HeldCheck waiting = waiting();
        QueueUpdate queue = QueueUpdate.of(List.of(waiting));
        relay.accept(HoldUpdate.list(List.of(waiting)));
        take();
        relay.queue(queue);
        relay.queue(queue);
        assertEquals(List.of("a queue [steve]"), take());
        claim(alex, "b");
        assertEquals(List.of("Alex UP []", "b queue [steve]"), take());

        relay.released(STEVE.checkId(), "a");
        assertEquals(Set.of("a queue []", "b queue []"), Set.copyOf(take()));
        assertFalse(new String(ProxyChannel.encode(queue)).contains("SECRET"));
    }

    @Test
    void aReleaseFromAnotherServerFreesThePlayerAtOnce() {
        heldOnA();
        relay.released(STEVE.checkId(), "b");
        assertEquals(List.of("Steve UP []"), take());
    }

    @Test
    void theBackendHearsWhereThePlayerIs() {
        heldOnA();
        relay.queue(QueueUpdate.of(List.of()));
        relay.queue(QueueUpdate.of(List.of()));
        claim(steve, "b");
        relay.left(steve, false);
        assertEquals(List.of("1 a", "1 b", "1 null"), places);
    }

    @Test
    void aPlaceTheBackendMissedIsToldAgainWithTheNextList() {
        heldOnA();
        answer = CompletableFuture.failedFuture(new IllegalStateException("down"));
        relay.queue(QueueUpdate.of(List.of()));
        assertEquals(List.of("1 a"), places);
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        relay.queue(QueueUpdate.of(List.of()));
        assertEquals(List.of("1 a", "1 a"), places);
    }

    @Test
    void anotherProxyThatToldAnOlderPlaceIsCorrected() {
        heldOnA();
        relay.queue(QueueUpdate.of(List.of()));
        relay.accept(HoldUpdate.list(List.of(at("a"))));
        relay.queue(QueueUpdate.of(List.of()));
        assertEquals(List.of("1 a"), places);
        relay.accept(HoldUpdate.list(List.of(at(null))));
        relay.queue(QueueUpdate.of(List.of()));
        assertEquals(List.of("1 a", "1 a"), places);
    }

    @Test
    void aPlaceOnItsWayIsNotToldTwice() {
        heldOnA();
        answer = new CompletableFuture<>();
        relay.queue(QueueUpdate.of(List.of()));
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        relay.queue(QueueUpdate.of(List.of()));
        assertEquals(List.of("1 a"), places);
    }

    @Test
    void afterARefusedKeyThereIsNoOldQueue() {
        heldOnA();
        relay.queue(QueueUpdate.of(List.of()));
        relay.noKey();
        take();
        claim(alex, "b");
        assertEquals(List.of("Alex REFUSED null"), take());
    }

    private static HeldCheck away() {
        return new HeldCheck(
                STEVE.checkId(),
                STEVE.playerNick(),
                STEVE.playerUuid(),
                STEVE.moderatorId(),
                STEVE.moderatorName(),
                STEVE.createdAt(),
                STEVE.url(),
                STEVE.code(),
                STEVE.client(),
                STEVE.failureCode(),
                STEVE.earlierUrl(),
                STEVE.server(),
                STEVE.attention(),
                STEVE.claim(),
                true);
    }

    private static HeldCheck waiting() {
        return new HeldCheck(
                STEVE.checkId(),
                "steve",
                null,
                null,
                null,
                STEVE.createdAt(),
                "url",
                "SECRET",
                null,
                null,
                null,
                null,
                new HeldCheck.Attention("broke_off", STEVE.createdAt()),
                null,
                false);
    }

    private static HeldCheck at(String server) {
        return new HeldCheck(
                STEVE.checkId(),
                "steve",
                null,
                null,
                null,
                STEVE.createdAt(),
                "url",
                null,
                null,
                null,
                null,
                server,
                null,
                null,
                false);
    }

    @Test
    void aBackendWithoutTheQueueIsNotTold() {
        heldOnA();
        claim(steve, "b");
        assertEquals(List.of(), places);
    }

    private void heldOnA() {
        claim(steve, "a");
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        take();
    }

    private void claim(Player player, String server) {
        current.put(player.getUsername(), server);
        relay.claim(player, server);
    }

    private RegisteredServer server(String name) {
        return fake(RegisteredServer.class, Map.of("sendPluginMessage", arguments -> sent(name, arguments)));
    }

    @Test
    void withoutAKeyNoClientReachesAServer() {
        PaperRequests requests = new PaperRequests(
                new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER),
                NOPLogger.NOP_LOGGER);
        ServerConnection server = fake(ServerConnection.class, Map.of());
        PluginMessageEvent event =
                new PluginMessageEvent(steve, server, GameServers.CHANNEL, "{'link':'REFUSED'}".getBytes());
        requests.onMessage(event);
        assertFalse(event.getResult().isAllowed());
    }

    @Test
    void aBrokenMessageFromAServerIsDropped() {
        ServerConnection server = fake(
                ServerConnection.class,
                Map.of("getServerInfo", arguments -> new ServerInfo("a", new InetSocketAddress(0))));
        PaperRequests requests = new PaperRequests(
                new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER),
                NOPLogger.NOP_LOGGER);
        PluginMessageEvent event = new PluginMessageEvent(server, steve, GameServers.CHANNEL, "{'action':".getBytes());
        requests.onMessage(event);
        assertFalse(event.getResult().isAllowed());
    }

    @Test
    void withoutAKeyAServerIsAnsweredAtOnce() {
        List<ProxyChannel.Answer> answers = new ArrayList<>();
        ServerConnection server = fake(
                ServerConnection.class,
                Map.of(
                        "getPlayer", arguments -> steve,
                        "getServerInfo", arguments -> new ServerInfo("a", new InetSocketAddress(0)),
                        "sendPluginMessage",
                                arguments -> answers.add(
                                        ProxyChannel.decode((byte[]) arguments[1], ProxyChannel.Answer.class))));
        ProxyChannel.Request request = new ProxyChannel.Request(
                new UUID(1, 2), Action.CREATE_CHECK, "en", "{\"playerUuid\":\"" + steve.getUniqueId() + "\"}");
        new PaperRequests(
                        new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER),
                        NOPLogger.NOP_LOGGER)
                .onMessage(new PluginMessageEvent(server, steve, GameServers.CHANNEL, ProxyChannel.encode(request)));
        assertEquals(List.of(new ProxyChannel.Answer(new UUID(1, 2), 502, "")), answers);
    }

    @Test
    void anotherServerEndsACheckOnlyFromTheQueue() {
        heldOnA();
        assertEquals(403, release("b"));
        relay.accept(HoldUpdate.list(List.of(waiting())));
        assertEquals(403, release("b", "left"));
        assertEquals(502, release("b"));
    }

    @Test
    void aCheckBelongsToTheServerThatStartedItBeforeTheListNamesIt() {
        relay.created(STEVE.checkId(), "a");
        assertTrue(relay.foreign(STEVE.checkId(), "b"));
        assertFalse(relay.foreign(ALEX.checkId(), "b"));
    }

    @Test
    void aReleaseFromTheQueueWaitsForTheBackend() {
        heldOnA();
        relay.accept(HoldUpdate.list(List.of(waiting())));
        assertEquals(502, release("b"));
        assertTrue(heldOn("b"));
        assertEquals(502, release("b"));
        assertFalse(heldOn("a"));
    }

    @Test
    void aServerOverTheLimitStillLetsItsPlayerGo() {
        RequestHandler handler =
                new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER);
        heldOnA();
        overLimit(handler);
        assertEquals(403, release(handler, "b", "left"));
        assertEquals(429, release(handler, "a", "released"));
        assertFalse(heldOn("b"));
        assertEquals(429, release(handler, "a", "released"));
    }

    @Test
    void aServerOverTheLimitLetsGoBeforeTheListNamesTheCheck() {
        RequestHandler handler =
                new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER);
        claim(steve, "a");
        relay.created(STEVE.checkId(), "a");
        overLimit(handler);
        assertEquals(429, release(handler, "a", "released"));
        relay.accept(HoldUpdate.list(List.of(STEVE)));
        assertFalse(heldOn("b"));
    }

    private void overLimit(RequestHandler handler) {
        for (int i = 0; i < RequestLimit.PER_MINUTE; i++) {
            assertEquals(502, ask(handler, "a", Action.CHECK_VERSION, "{}"));
        }
        assertEquals(429, ask(handler, "a", Action.CHECK_VERSION, "{}"));
        assertEquals(502, ask(handler, "b", Action.CHECK_VERSION, "{}"));
    }

    // the backend is down
    private int release(String asker) {
        return release(asker, "released");
    }

    private int release(String asker, String reason) {
        return release(
                new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER),
                asker,
                reason);
    }

    private static int release(RequestHandler handler, String asker, String reason) {
        return ask(
                handler,
                asker,
                Action.RELEASE_CHECK,
                "{\"checkId\":\"" + STEVE.checkId() + "\",\"reason\":\"" + reason + "\"}");
    }

    private static int ask(RequestHandler handler, String asker, Action action, String body) {
        ServerConnection server = fake(
                ServerConnection.class,
                Map.of("getServerInfo", arguments -> new ServerInfo(asker, new InetSocketAddress(0))));
        return handler.handle(server, new ProxyChannel.Request(new UUID(1, 2), action, "en", body))
                .join()
                .status();
    }

    private boolean heldOn(String server) {
        claim(steve, server);
        return take().stream().anyMatch(sent -> sent.startsWith("Steve UP [1]"));
    }

    @Test
    void anUnknownRequestIsNotAnswered() {
        ServerConnection server = fake(
                ServerConnection.class,
                Map.of(
                        "getPlayer",
                        arguments -> steve,
                        "getServerInfo",
                        arguments -> new ServerInfo("a", new InetSocketAddress(0))));
        byte[] later = "{\"action\":\"check.later\",\"language\":\"en\",\"body\":\"{}\"}".getBytes();
        PluginMessageEvent event = new PluginMessageEvent(server, steve, GameServers.CHANNEL, later);
        new PaperRequests(
                        new RequestHandler(() -> null, relay, new GameServers(proxy), null, NOPLogger.NOP_LOGGER),
                        NOPLogger.NOP_LOGGER)
                .onMessage(event);
        assertFalse(event.getResult().isAllowed());
    }

    @Test
    void aBackendWithoutListsSendsNothing() {
        claim(steve, "a");
        relay.accept(HoldUpdate.link(HoldUpdate.Link.DOWN));
        relay.accept(HoldUpdate.link(HoldUpdate.Link.REFUSED));
        claim(steve, "b");
        assertEquals(List.of(), take());
    }

    private List<String> take() {
        List<String> taken = List.copyOf(sent);
        sent.clear();
        return taken;
    }

    private boolean sent(String receiver, Object[] arguments) {
        QueueUpdate queue = ProxyChannel.decode((byte[]) arguments[1], QueueUpdate.class);
        if (queue.queue() != null) {
            return sent.add(receiver + " queue "
                    + queue.queue().stream()
                            .map(QueueUpdate.Waiting::playerNick)
                            .toList());
        }
        HoldUpdate update = ProxyChannel.decode((byte[]) arguments[1], HoldUpdate.class);
        List<Long> checks = update.checks() == null
                ? null
                : update.checks().stream()
                        .map(check -> check.checkId().getLeastSignificantBits())
                        .toList();
        return sent.add(receiver + " " + update.link() + " " + checks + (update.arrived() ? " arrived" : "")
                + (update.left() ? " left" : ""));
    }

    private Player player(String nick) {
        ServerConnection server = fake(
                ServerConnection.class,
                Map.of(
                        "sendPluginMessage", arguments -> sent(nick, arguments),
                        "getServerInfo", arguments -> new ServerInfo(current.get(nick), new InetSocketAddress(0))));
        return fake(
                Player.class,
                Map.of(
                        "getUsername", arguments -> nick,
                        "getUniqueId", arguments -> UUID.nameUUIDFromBytes(nick.getBytes()),
                        "getCurrentServer", arguments -> Optional.of(server)));
    }

    private static HeldCheck check(long id, String nick) {
        return new HeldCheck(
                new UUID(0, id),
                nick,
                null,
                null,
                null,
                "2026-12-25T10:00:00Z",
                "url",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false);
    }

    private static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> methods) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> methods.get(method.getName()).apply(arguments)));
    }
}
