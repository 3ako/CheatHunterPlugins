package ch.zako.cheathunter.server.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.server.config.CheckLogSettings;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.Place;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.FakeServer;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.CheckBackend;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModeratorQueueTest {
    private static final String SINCE = "2026-12-25T10:00:00Z";
    private static final int TRAVEL = 15;

    private final FakePlayer moderator = new FakePlayer(1, "Mod", Procedure.PERMISSION);
    private final FakePlayer another = new FakePlayer(2, "Other", Procedure.PERMISSION);
    private final FakePlayer suspect = new FakePlayer(3, "Alex");
    private final FakeServer server = new FakeServer();
    private final List<String> requests = new ArrayList<>();
    private final List<String> travels = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private int refreshes;
    private String claimedAt = SINCE;
    private Reply reply = new Reply(200, "{}");
    private Procedure procedure;
    private BackendApi api;
    private Messages messages;
    private QueueMenu menu;
    private ModeratorQueue queue;

    @BeforeEach
    void start(@TempDir Path directory) throws IOException {
        server.online.addAll(List.of(moderator, suspect));
        messages = Messages.load(directory, "en");
        EventBus events = new EventBus();
        api = new BackendApi(
                (asker, action, body) -> {
                    requests.add(action.wireName());
                    return reply == null
                            ? CompletableFuture.failedFuture(new IllegalStateException("down"))
                            : CompletableFuture.completedFuture(reply);
                },
                events);
        ProcedureSettings settings = new ProcedureSettings(
                true,
                false,
                Set.of(),
                new Place("", 0, 0, 0, 0, 0),
                "",
                0,
                false,
                false,
                0,
                0,
                0,
                List.of(),
                List.of(),
                false,
                0,
                true,
                false,
                List.of(),
                "",
                "page");
        CheckLog log = new CheckLog(
                new CheckLogSettings(CheckLogSettings.Type.NONE, "", null), directory, server.logger(), Runnable::run);
        procedure = new Procedure(
                server,
                settings,
                List.of("c"),
                messages,
                events,
                log,
                idle(CheckWindow.class),
                idle(HoldingPlace.class));
        procedure.connect(idle(CheckBackend.class));
        menu = new QueueMenu() {
            @Override
            public void open(ServerPlayer opener, ModeratorQueue shown) {
                opened.add(opener.nick());
            }

            @Override
            public void refresh(ModeratorQueue shown) {
                refreshes++;
            }

            @Override
            public void closeAll() {}
        };
        queue = create();
    }

    private ModeratorQueue create() {
        return new ModeratorQueue(
                server, api, messages, procedure, menu, (player, to) -> travels.add(player.nick() + " " + to), true);
    }

    @Test
    void theBarIsForModeratorsWhoAreNotCheckedThemselves() {
        server.pass(1);
        assertEquals(Set.of(), server.barViewers);
        queue.update(of(waiting(1, "a", null), waiting(2, "a", another)));
        assertEquals(Set.of("Mod"), server.barViewers);
        assertTrue(server.barText.endsWith(": 1"), server.barText);

        procedure.update(HoldUpdate.list(List.of(new HeldCheck(
                new UUID(0, 9),
                "Mod",
                moderator.id(),
                null,
                null,
                SINCE,
                "url",
                "A",
                null,
                null,
                null,
                null,
                null,
                null,
                false))));
        assertEquals(Set.of(), server.barViewers);
        queue.open(moderator);
        assertEquals(List.of(), opened);

        assertTrue(procedure.release(new UUID(0, 9), another));
        assertEquals(Set.of("Mod"), server.barViewers);
        server.online.add(another);
        queue.joined(another);
        assertEquals(Set.of("Mod", "Other"), server.barViewers);
    }

    @Test
    void aMenuIsOnlyForABackendWithTheQueue() {
        queue.open(moderator);
        assertTrue(last(moderator).contains("not available"));
        queue.update(of());
        queue.open(moderator);
        assertTrue(last(moderator).contains("Nobody"));
        queue.update(of(waiting(1, "a", null)));
        queue.open(suspect);
        queue.open(moderator);
        assertEquals(List.of("Mod"), opened);
    }

    @Test
    void aNameFromOutsideHasNoColorsAndNothingInvisible() {
        Waiting odd = new Waiting(
                new UUID(0, 1),
                "Alex",
                null,
                "url",
                "§clob\u200bby",
                "§kreason",
                SINCE,
                new HeldCheck.Claim("x", "<red>§4Boss", SINCE));
        String text =
                queue.texts().lines(odd, 0).stream().map(FakePlayer::plain).collect(Collectors.joining());
        assertTrue(text.contains("clobby") && text.contains("kreason") && text.contains("<red>4Boss"), text);
        assertFalse(text.contains("§"), text);
    }

    @Test
    void whoTakesAPlayerOfThisServerIsTeleportedOnce() {
        Waiting free = waiting(1, "a", null);
        queue.update(of(free));
        queue.take(moderator, free);
        queue.update(of(waiting(1, "a", moderator)));
        queue.joined(moderator);
        assertEquals(List.of("teleported to Alex"), texts(moderator));
        assertEquals(List.of(), travels);
    }

    @Test
    void whoComesFromAnotherServerIsTeleportedOnceForAClaim() {
        QueueUpdate taken = of(waiting(1, "a", moderator));
        queue.joined(moderator);
        queue.update(taken);
        server.online.remove(moderator);
        queue.left(moderator);
        queue.update(of(waiting(1, "a", moderator), waiting(2, "b", null)));
        server.online.add(moderator);
        queue.joined(moderator);
        assertEquals(List.of("teleported to Alex"), texts(moderator));
    }

    @Test
    void theTimerOfAnEarlierArrivalDoesNotForgetTheNextOne() {
        queue.joined(moderator);
        server.pass(TRAVEL - 5);
        queue.left(moderator);
        queue.joined(moderator);
        server.pass(5);
        queue.update(of(waiting(1, "a", moderator)));
        assertEquals(List.of("teleported to Alex"), texts(moderator));
    }

    @Test
    void aClaimThatWasNotRenewedIsInTheLog() {
        queue.update(of(waiting(1, "a", moderator)));
        reply = null;
        server.pass(120);
        assertEquals(1, server.warnings.size(), server.warnings::toString);
    }

    @Test
    void aNewClaimTeleportsEvenIfTheListWasNotSeenBetween() {
        queue.joined(moderator);
        queue.update(of(waiting(1, "a", moderator)));
        claimedAt = "2026-12-25T10:09:00Z";
        queue.joined(moderator);
        queue.update(of(waiting(1, "a", moderator)));
        assertEquals(2, texts(moderator).size());
    }

    @Test
    void whoCouldNotMoveGivesThePlayerBack() {
        server.online.remove(suspect);
        queue.take(moderator, waiting(1, "b", null));
        assertEquals(List.of("Mod b"), travels);
        server.pass(TRAVEL);
        assertEquals(List.of("check.claim", "check.unclaim"), requests);
        assertTrue(last(moderator).contains("Could not go"));
    }

    @Test
    void aClaimThatWasNotGivenBackIsInTheLog() {
        server.online.remove(suspect);
        queue.take(moderator, waiting(1, "b", null));
        reply = null;
        server.pass(TRAVEL);
        assertEquals(1, server.warnings.size(), server.warnings::toString);
        assertTrue(server.warnings.get(0).contains("was not taken back"), server.warnings::toString);
    }

    @Test
    void anOldTripDoesNotGiveBackANewClaim() {
        server.online.remove(suspect);
        queue.take(moderator, waiting(1, "b", null));
        server.pass(TRAVEL - 5);
        queue.take(moderator, waiting(1, "b", null));
        server.pass(5);
        assertEquals(List.of("check.claim", "check.claim"), requests);
        server.pass(TRAVEL - 5);
        assertEquals(List.of("check.claim", "check.claim", "check.unclaim"), requests);
    }

    @Test
    void theSameQueueAgainChangesNothing() {
        queue.update(of(waiting(1, "a", null)));
        queue.update(of(waiting(1, "a", null)));
        assertEquals(1, refreshes);
        queue.update(of(waiting(1, "a", null), waiting(2, "a", null)));
        assertEquals(2, refreshes);
        assertTrue(server.barText.endsWith(": 2"), server.barText);
    }

    @Test
    void anEmptyQueueIsShownOnce() {
        queue.update(of(waiting(1, "a", null)));
        server.pass(2);
        assertEquals(3, refreshes);
        queue.update(of());
        server.pass(5);
        assertEquals(4, refreshes);
        assertEquals(Set.of(), server.barViewers);
        queue.update(of(waiting(1, "a", null)));
        assertEquals(Set.of("Mod"), server.barViewers);
    }

    @Test
    void theFirstQueueCallsForWhoWaitsEvenIfItIsEmpty() {
        List<String> calls = new ArrayList<>();
        procedure.connect((CheckBackend) Proxy.newProxyInstance(
                CheckBackend.class.getClassLoader(),
                new Class<?>[] {CheckBackend.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("askForModerator")) {
                        calls.add((String) arguments[1]);
                    }
                    return CompletableFuture.completedFuture(null);
                }));
        procedure.update(HoldUpdate.list(List.of(new HeldCheck(
                new UUID(0, 9),
                "Alex",
                suspect.id(),
                null,
                null,
                SINCE,
                "url",
                null,
                HeldCheck.Client.FAILED,
                "other",
                null,
                null,
                null,
                null,
                false))));
        assertEquals(List.of(), calls);
        queue.update(of());
        queue.update(of());
        assertEquals(List.of("broke_off"), calls);
    }

    @Test
    void aRefusedKeyEmptiesTheQueue() {
        queue.update(of(waiting(1, "a", null)));
        assertEquals(Set.of("Mod"), server.barViewers);
        queue.refused();
        assertEquals(Set.of(), server.barViewers);
        assertEquals(List.of(), queue.waiting());
    }

    @Test
    void aPlayerOfAnotherModeratorIsNotTaken() {
        reply = new Reply(
                409, "{\"code\":\"check_claimed\",\"message\":\"\",\"params\":{\"moderatorName\":\"Other\"}}");
        queue.take(moderator, waiting(1, "a", null));
        assertTrue(last(moderator).contains("Other"));
        queue.release(moderator, waiting(1, "a", another));
        assertTrue(last(moderator).contains("Other"));
        assertEquals(List.of("check.claim"), requests);
    }

    @Test
    void whoDoesNotWaitAnyMoreIsSaidToBeSo() {
        reply = new Reply(409, "{\"code\":\"check_not_waiting\",\"message\":\"\"}");
        queue.take(moderator, waiting(1, "a", null));
        assertTrue(last(moderator).contains("is not waiting"), last(moderator));
    }

    @Test
    void aReleaseThatDidNotWorkLeavesThePlayerInTheQueue() {
        Waiting waiting = waiting(1, "b", null);
        queue.update(of(waiting));
        reply = null;
        queue.release(moderator, waiting);
        assertEquals(1, queue.waiting().size());
        assertTrue(server.barText.endsWith(": 1"), server.barText);
        assertTrue(last(moderator).contains("service is unavailable"), last(moderator));
        server.pass(60);
        assertEquals(List.of("check.release"), requests);
        reply = new Reply(200, "{}");
        queue.release(moderator, waiting);
        assertEquals(List.of(), queue.waiting());
        assertEquals(List.of("check.release", "check.release"), requests);
    }

    @Test
    void onlyWhoIsHereKeepsTheirPlayers() {
        queue.update(of(waiting(1, "a", moderator), waiting(2, "a", another)));
        server.pass(120);
        assertEquals(List.of("check.claim"), requests);
        moderator.permissions().clear();
        server.pass(120);
        assertEquals(List.of("check.claim"), requests);
        assertFalse(queue.allowed(moderator));
    }

    private static QueueUpdate of(Waiting... waiting) {
        return new QueueUpdate(List.of(waiting));
    }

    private Waiting waiting(long check, String place, FakePlayer claimer) {
        return new Waiting(
                new UUID(0, check),
                "Alex",
                suspect.id(),
                "url",
                place,
                "broke_off",
                SINCE,
                claimer == null ? null : new HeldCheck.Claim(claimer.id().toString(), claimer.nick(), claimedAt));
    }

    private static String last(FakePlayer player) {
        List<String> texts = texts(player);
        return texts.get(texts.size() - 1);
    }

    private static List<String> texts(FakePlayer player) {
        return player.received().stream().map(FakePlayer::plain).toList();
    }

    private static <T> T idle(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> method.getReturnType() == boolean.class
                        ? false
                        : method.getReturnType() == CompletableFuture.class
                                ? CompletableFuture.completedFuture(null)
                                : null));
    }
}
