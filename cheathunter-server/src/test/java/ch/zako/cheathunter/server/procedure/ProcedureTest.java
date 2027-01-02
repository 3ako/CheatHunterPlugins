package ch.zako.cheathunter.server.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.api.event.CheckResultEvent.Verdict;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.server.config.CheckLogSettings;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.Place;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.FakeServer;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProcedureTest {
    private static final int TIMER = 60;
    private static final int MODERATOR_WAIT = 30;
    private static final int RETURN = 5;
    private static final int RETRY = 30;
    private static final int JUST_AFTER = 20;
    private static final UUID CHECK = new UUID(9, 9);

    private final FakePlayer suspect = new FakePlayer(1, "Alex");
    private final FakePlayer moderator = new FakePlayer(2, "Mod", Procedure.PERMISSION);
    private final FakePlayer another = new FakePlayer(3, "Other", Procedure.PERMISSION);
    private final FakeServer server = new FakeServer();
    private final FakeWindow window = new FakeWindow();
    private final FakePlace place = new FakePlace();
    private final List<CheckEndEvent.Reason> ends = new ArrayList<>();
    private final List<UUID> cancelled = new ArrayList<>();
    private String status = "{'status':'created'}";
    private final List<String> releases = new ArrayList<>();
    private boolean siteDown;
    private String taker;
    private final List<String> asked = new ArrayList<>();
    private final List<String> claims = new ArrayList<>();
    private boolean elsewhere;
    private String earlier;
    private int timer = TIMER;
    private int callDelay;
    private boolean behindProxy;
    private String confessButton = "I cheat";
    private String quitCommand = "quit <player> by <moderator> <check>";
    private Procedure procedure;

    @BeforeEach
    void start(@TempDir Path directory) throws IOException {
        create(directory, true);
    }

    private void create(Path directory, boolean enabled) throws IOException {
        server.online.addAll(List.of(suspect, moderator, another));
        EventBus events = new EventBus();
        events.subscribe(CheckEndEvent.class, event -> {
            ends.add(event.reason());
            earlier = event.earlierUrl();
        });
        ProcedureSettings settings = new ProcedureSettings(
                enabled,
                true,
                Set.of(),
                new Place("jail", 0, 0, 0, 0, 0),
                "",
                RETURN,
                true,
                true,
                0,
                timer,
                callDelay,
                List.of("ban <player> by <moderator>"),
                List.of(quitCommand),
                behindProxy,
                MODERATOR_WAIT,
                true,
                false,
                List.of("warn <player> by <moderator>"),
                confessButton,
                "page");
        procedure = new Procedure(
                server,
                settings,
                List.of("cheathunter"),
                Messages.load(directory, "en"),
                events,
                new CheckLog(
                        new CheckLogSettings(CheckLogSettings.Type.NONE, "", null),
                        directory,
                        server.logger(),
                        Runnable::run),
                window,
                place);
        procedure.connect(site);
    }

    private final CheckBackend site = new CheckBackend() {
        @Override
        public void cancel(Sender asker, UUID check) {
            cancelled.add(check);
        }

        @Override
        public CompletableFuture<Void> release(UUID check, String reason) {
            releases.add(reason + " " + check.getLeastSignificantBits());
            return siteDown
                    ? CompletableFuture.failedFuture(new IllegalStateException("down"))
                    : CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Boolean> elsewhere(UUID check) {
            return siteDown
                    ? CompletableFuture.failedFuture(new IllegalStateException("nobody online"))
                    : CompletableFuture.completedFuture(elsewhere);
        }

        @Override
        public CompletableFuture<CheckStatus> status(UUID check) {
            return status == null
                    ? CompletableFuture.failedFuture(new IllegalStateException("down"))
                    : CompletableFuture.completedFuture(new Gson().fromJson(status, CheckStatus.class));
        }

        @Override
        public CompletableFuture<Void> askForModerator(UUID check, String reason) {
            asked.add(reason);
            return siteDown
                    ? CompletableFuture.failedFuture(new IllegalStateException("down"))
                    : CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<String> claim(UUID check, ServerPlayer moderator) {
            claims.add(moderator.nick());
            return CompletableFuture.completedFuture(taker);
        }
    };

    @Test
    void chatOfACheckedPlayerReachesModeratorsAsPlainText() {
        FakePlayer stranger = new FakePlayer(4, "Stranger");
        server.online.add(stranger);
        procedure.chat(suspect, "§chi <player> <red>");
        for (FakePlayer reader : List.of(moderator, another, suspect)) {
            assertEquals(
                    List.of("Check » Alex: chi <player> <red>"),
                    reader.received().stream().map(FakePlayer::plain).collect(Collectors.toList()));
        }
        assertEquals(List.of(), stranger.received());
    }

    @Test
    void onlyTheOwnerReleasesWhileOnline() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("alex", another);
        assertTrue(procedure.frozen(suspect.id()));

        server.online.remove(moderator);
        procedure.release("alex", another);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.RELEASED), ends);
        assertEquals(List.of(CHECK), cancelled);
    }

    @Test
    void anAutomaticCheckIsNotEndedByTheSuspect() {
        check(suspect, null, Release.BY_MODERATOR);
        procedure.release("Alex", suspect);
        assertTrue(procedure.frozen(suspect.id()));
        procedure.release("Alex", moderator);
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void aCheckedModeratorDoesNotEndTheirOwnCheckOnceTheOtherHasLeft() {
        check(another, moderator, Release.BY_MODERATOR);
        server.online.remove(moderator);
        procedure.release("Other", another);
        procedure.confess("Other", another);
        assertTrue(procedure.frozen(another.id()));
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void walkingOpensTheWindowAtMostOnceASecond() {
        window.onWalk.accept(another);
        check(suspect, moderator, Release.BY_MODERATOR);
        int before = window.shown;
        window.onWalk.accept(suspect);
        window.onWalk.accept(suspect);
        assertEquals(before + 1, window.shown);
        server.pass(2);
        window.onWalk.accept(suspect);
        assertEquals(before + 2, window.shown);
    }

    @Test
    void theBackButtonOpensTheWindowAtMostOnceASecond() {
        check(suspect, moderator, Release.BY_MODERATOR);
        int before = window.shown;
        int closed = window.closed;
        window.onBack.accept(suspect);
        window.onBack.accept(suspect);
        assertEquals(before + 1, window.shown);
        assertEquals(closed + 1, window.closed);
        server.pass(2);
        window.onBack.accept(suspect);
        assertEquals(before + 2, window.shown);
    }

    @Test
    void whoDidNotStartTheClientInTimeIsPunishedOnce() {
        check(suspect, moderator, Release.BY_MODERATOR);
        server.pass(TIMER - 1);
        assertEquals(List.of(), server.consoleCommands);
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.TIMED_OUT), ends);
    }

    @Test
    void aClientOnlyTheBackendKnowsAboutSavesFromThePunishment() {
        status = "{'status':'connected','connectedAt':'2026-12-24T10:00:00Z'}";
        check(suspect, moderator, Release.BY_MODERATOR);
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(suspect.id()));
    }

    @Test
    void aNickThatChangesTheCommandIsNotPutIntoIt() {
        FakePlayer everybody = new FakePlayer(4, "@a");
        server.online.add(everybody);
        check(everybody, moderator, Release.BY_MODERATOR);
        procedure.confess("@a", moderator);
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(everybody.id()));
    }

    @Test
    void whoeverCalledAModeratorIsReleasedIfNobodyCame() {
        check(suspect, moderator, Release.BY_MODERATOR);
        window.onCall.accept(suspect);
        server.pass(MODERATOR_WAIT);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.NO_MODERATOR), ends);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aModeratorWhoCameStopsTheTimerAndOwnsTheCheck() {
        check(suspect, moderator, Release.BY_MODERATOR);
        window.onCall.accept(suspect);
        procedure.take("Alex", another);
        server.pass(TIMER * 2);
        procedure.release("Alex", moderator);
        assertTrue(procedure.frozen(suspect.id()));
        procedure.release("Alex", another);
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void theUploadReleasesOnlyWhoIsToBeReleasedByIt() {
        check(suspect, null, Release.BY_MODERATOR);
        procedure.uploaded(CHECK);
        assertTrue(procedure.frozen(suspect.id()));
        procedure.release("Alex", moderator);

        check(suspect, null, Release.AFTER_UPLOAD);
        procedure.uploaded(new UUID(0, 0));
        assertTrue(procedure.frozen(suspect.id()));
        procedure.uploaded(CHECK);
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void theDialogWaitsForTheTeleport() {
        place.teleport = new CompletableFuture<>();
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(0, window.shown);
        place.teleport.complete(true);
        assertEquals(1, window.shown);
    }

    @Test
    void theDialogIsShownEvenIfTheTeleportFailed() {
        place.teleport = CompletableFuture.failedFuture(new IllegalStateException());
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(1, window.shown);
    }

    @Test
    void noDialogIfTheWaitEndedDuringTheTeleport() {
        place.teleport = new CompletableFuture<>();
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.clientStarted(suspect.id());
        place.teleport.complete(true);

        place.teleport = new CompletableFuture<>();
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("Alex", moderator);
        place.teleport.complete(true);

        place.teleport = new CompletableFuture<>();
        check(suspect, moderator, Release.BY_MODERATOR);
        server.online.remove(suspect);
        place.teleport.complete(true);
        assertEquals(0, window.shown);
    }

    @Test
    void aRecentlyCheckedPcReleasesWithoutPunishment() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.pcRecentlyChecked(new UUID(0, 0), null);
        assertTrue(procedure.frozen(suspect.id()));

        procedure.pcRecentlyChecked(CHECK, "https://site/earlier");
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.PC_RECENTLY_CHECKED), ends);
        assertEquals("https://site/earlier", earlier);
        assertEquals(List.of(), cancelled);
        assertEquals("https://site/earlier", lastLink(moderator));
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void withoutTheEarlierPageTheModeratorGetsThisOne() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.pcRecentlyChecked(CHECK, null);
        assertEquals("url", lastLink(moderator));
    }

    @Test
    void theTimeRunningOutOnARecentlyCheckedPcIsNotPunished() {
        status = "{'status':'failed','failureCode':'check_device_cooldown'}";
        check(suspect, moderator, Release.BY_MODERATOR);
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void theReturnWaitsForTheCountdown() {
        release();
        assertFalse(procedure.frozen(suspect.id()));
        server.pass(RETURN - 1);
        assertEquals(0, place.returned);
        assertEquals(RETURN, suspect.countdowns().size());
        server.pass(1);
        assertEquals(1, place.returned);
        assertEquals(List.of(), suspect.countdowns());
        server.pass(RETURN);
        assertEquals(1, place.returned);
    }

    @Test
    void theModeratorHearsThatThePlayerWasNotTeleported() {
        place.teleport = CompletableFuture.completedFuture(false);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(1, notTaken());
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(1, window.shown);
    }

    @Test
    void anErrorOfTheTeleportIsToldToo() {
        place.teleport = CompletableFuture.failedFuture(new IllegalStateException());
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(1, notTaken());
        assertEquals(1, window.shown);
    }

    @Test
    void aSuccessfulTeleportIsNotTold() {
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(0, notTaken());
    }

    @Test
    void aTeleportElsewhereCancelsTheReturn() {
        release();
        procedure.teleported(suspect);
        server.pass(RETURN * 2);
        assertEquals(0, place.returned);
        assertFalse(place.saved);
        assertEquals(List.of(), suspect.countdowns());
    }

    @Test
    void aTeleportDuringTheCheckKeepsThePlaceToReturnTo() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.teleported(suspect);
        assertTrue(place.saved);
    }

    @Test
    void whoLeftDuringTheCountdownReturnsAtTheNextJoin() {
        release();
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        server.pass(RETURN * 2);
        assertEquals(0, place.returned);
        server.online.add(suspect);
        procedure.appeared(suspect);
        assertEquals(1, place.returned);
    }

    @Test
    void aNewCheckStopsTheCountdown() {
        release();
        check(suspect, moderator, Release.BY_MODERATOR);
        server.pass(RETURN * 2);
        assertEquals(0, place.returned);
        assertTrue(place.saved);
        assertEquals(List.of(), suspect.countdowns());
    }

    @Test
    void thePlayerConfessesWithTheButton() {
        check(suspect, moderator, Release.BY_MODERATOR);
        Consumer<ServerPlayer> confess = window.onConfess;
        confess.accept(suspect);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.CONFESSED), ends);
        // the dialog of a finished check may still be open
        confess.accept(suspect);
        assertEquals(List.of("warn Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aConfessionIsNoWayOutOfARunningCheck() {
        check(suspect, moderator, Release.BY_MODERATOR);
        Consumer<ServerPlayer> confess = window.onConfess;
        procedure.clientStarted(suspect.id());
        confess.accept(suspect);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void whoBrokeTheCheckOffCannotConfess() {
        list(waiting(CHECK));
        assertNotNull(window.onConfess);
        list(held(CHECK, "started", null, ""));
        list(held(CHECK, "lost", "CODE", ""));
        assertNull(window.onConfess);
    }

    @Test
    void theButtonDoesNothingAfterAReload() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.stop();
        window.onConfess.accept(suspect);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void withoutATextThereIsNoButtonToConfess(@TempDir Path directory) throws IOException {
        confessButton = "";
        create(directory, true);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertNull(window.onConfess);
        procedure.confess(suspect);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void thePunishedReturnWithoutACountdown() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.confess("Alex", moderator);
        assertEquals(List.of(), suspect.countdowns());
        server.pass(1);
        assertEquals(1, place.returned);
    }

    @Test
    void afterARestartThePlayerIsHeldAgain() {
        list(waiting(CHECK));
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(1, window.shown);
        procedure.release("Alex", another);
        assertTrue(procedure.frozen(suspect.id()));
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
        assertEquals(List.of("timed_out 9"), releases);
        assertEquals(List.of(), cancelled);
    }

    @Test
    void whoIsNotOnlineIsHeldAtTheJoin() {
        server.online.remove(suspect);
        list(waiting(CHECK));
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
        assertFalse(procedure.frozen(suspect.id()));

        server.online.add(suspect);
        procedure.appeared(suspect);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(0, place.returned);
        server.pass(1);
        assertEquals(1, window.shown);
    }

    @Test
    void aCheckGoneFromTheListReleases() {
        list(waiting(CHECK));
        list();
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.RELEASED), ends);
        assertEquals(List.of(), releases);
    }

    @Test
    void aListOlderThanTheCheckDoesNotReleaseIt() {
        list();
        check(suspect, moderator, Release.BY_MODERATOR);
        list();
        assertTrue(procedure.frozen(suspect.id()));
        list(waiting(CHECK));
        assertEquals(1, window.shown);
        list();
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void aLostClientGetsTheCodeAndANewTimer() {
        status = "{'status':'connected','connectedAt':'2026-12-24T10:00:00Z'}";
        list(waiting(CHECK));
        list(held(CHECK, "connected", null, ""));
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(1, window.shown);

        list(held(CHECK, "lost", "CODE", ""));
        assertEquals(2, window.shown);
        list(held(CHECK, "lost", "CODE", ""));
        assertEquals(2, window.shown);
        server.pass(TIMER - 1);
        assertEquals(List.of(), server.consoleCommands);
        server.pass(1);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aLostClientThatIsBackIsNotPunished() {
        list(held(CHECK, "lost", "CODE", ""));
        list(held(CHECK, "connected", null, ""));
        server.pass(TIMER * 2);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(suspect.id()));
    }

    @Test
    void theBarTellsThatTheClientIsAwayUntilItIsBackOrLost() {
        String away = ",'clientAway':true";
        list(waiting(CHECK));
        list(held(CHECK, "connected", null, ""));
        assertEquals("GREEN Check of Alex: CheatHunter is running", bar());

        list(held(CHECK, "connected", null, away));
        String waits = "YELLOW Check of Alex: connection to CheatHunter lost, waiting for it to come back";
        assertEquals(waits, bar());
        server.pass(TIMER * 2);
        assertEquals(waits, bar());
        assertEquals(List.of(), server.consoleCommands);

        list(held(CHECK, "connected", null, ""));
        assertEquals("GREEN Check of Alex: CheatHunter is running", bar());

        list(held(CHECK, "connected", null, away));
        list(held(CHECK, "lost", "CODE", ""));
        assertTrue(bar().startsWith("YELLOW Check of Alex: ") && bar().endsWith(" left"), bar());
        list(held(CHECK, "connected", null, away));
        assertEquals(waits, bar());
        list(held(CHECK, "done", null, ""));
        assertEquals("GREEN Check of Alex: CheatHunter is running", bar());
    }

    @Test
    void aPlayerWhoComesWithTheClientAwaySeesItAtOnce() {
        update(suspect, held(CHECK, "connected", null, ",'clientAway':true"));
        assertTrue(bar().startsWith("YELLOW Check of Alex: connection to CheatHunter lost"), bar());
    }

    private String bar() {
        return server.barColor.name() + " " + server.barText;
    }

    @Test
    void withoutALinkTheTimerStands() {
        list(waiting(CHECK));
        server.pass(TIMER - 1);
        procedure.update(HoldUpdate.link(HoldUpdate.Link.DOWN));
        server.pass(TIMER * 3);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        list(waiting(CHECK));
        server.pass(1);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aReleaseWithoutALinkIsSentAgainAndHolds() {
        list(waiting(CHECK));
        siteDown = true;
        procedure.update(HoldUpdate.link(HoldUpdate.Link.DOWN));
        procedure.release("Alex", moderator);
        assertFalse(procedure.frozen(suspect.id()));
        siteDown = false;
        list(waiting(CHECK));
        assertFalse(procedure.frozen(suspect.id()));
        server.pass(30);
        assertEquals(List.of("released 9", "released 9"), releases);
        server.pass(60);
        assertEquals(2, releases.size());

        list();
        list(waiting(new UUID(0, 5)));
        assertTrue(procedure.frozen(suspect.id()));
    }

    @Test
    void aRefusedKeyReleasesEverybody() {
        list(waiting(CHECK));
        procedure.update(HoldUpdate.link(HoldUpdate.Link.REFUSED));
        procedure.update(HoldUpdate.link(HoldUpdate.Link.REFUSED));
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.RELEASED), ends);
        assertEquals(List.of(), releases);
    }

    @Test
    void everyEndTellsItsReason() {
        list();
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("Alex", moderator);
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.confess("Alex", moderator);
        check(suspect, null, Release.AFTER_UPLOAD);
        procedure.uploaded(CHECK);
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.pcRecentlyChecked(CHECK, null);
        check(suspect, moderator, Release.BY_MODERATOR);
        window.onCall.accept(suspect);
        server.pass(MODERATOR_WAIT);
        assertEquals(
                List.of("released 9", "confessed 9", "uploaded 9", "pc_recently_checked 9", "no_moderator 9"),
                releases);
        assertEquals(List.of(), cancelled);
    }

    @Test
    void whoWaitsForAModeratorIsNotAskedForTheCodeAgain() {
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        list(held(CHECK, "failed", null, ",'failureCode':'check_cancelled'"));
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(1, window.shown);
        server.pass(MODERATOR_WAIT);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void theListTellsAboutARecentlyCheckedPc() {
        list(held(CHECK, "failed", null, ",'failureCode':'check_device_cooldown','earlierUrl':'https://site/1'"));
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(CheckEndEvent.Reason.PC_RECENTLY_CHECKED), ends);
        assertEquals("https://site/1", earlier);
    }

    @Test
    void aCheckOfAnotherServerGoesOnForWhoIsExemptHere() {
        suspect.permissions().add("cheathunter.exempt");
        update(suspect, waiting(CHECK));
        assertTrue(procedure.frozen(suspect.id()));
        quit();
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void anAutomaticCheckFromTheListEndsWithTheUpload() {
        HeldCheck check = held(CHECK, "done", null, "");
        list(new HeldCheck(
                check.checkId(),
                "alex",
                null,
                null,
                null,
                check.createdAt(),
                "url",
                null,
                check.client(),
                null,
                null,
                null,
                null,
                null,
                false));
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of("uploaded 9"), releases);
    }

    @Test
    void aClaimStopsTheWaitAndItsEndStartsItAnew() {
        procedure.queueStarted();
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        assertEquals(List.of("cant_download"), asked);
        server.pass(MODERATOR_WAIT - 1);

        String attention = ",'attention':{'reason':'cant_download','at':'2026-12-25T10:05:00Z'}";
        String claim = ",'claim':{'moderatorId':'" + another.id() + "','moderatorName':'Other'}";
        list(held(CHECK, "failed", null, attention + claim));
        server.pass(MODERATOR_WAIT * 2);
        assertTrue(procedure.frozen(suspect.id()));
        procedure.release("Alex", moderator);
        assertTrue(procedure.frozen(suspect.id()));

        list(held(CHECK, "failed", null, attention));
        server.pass(MODERATOR_WAIT - 1);
        assertTrue(procedure.frozen(suspect.id()));
        server.pass(1);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void whoRanOutOfTimeWaitsForAModeratorAfterARestartToo() {
        procedure.queueStarted();
        list(held(CHECK, "waiting", "A", ",'attention':{'reason':'timed_out','at':'2026-12-25T10:05:00Z'}"));
        server.pass(TIMER * 3);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.release(CHECK, another));
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void theCallIsRepeatedUntilTheSiteAnswers() {
        procedure.queueStarted();
        siteDown = true;
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        server.pass(RETRY - 1);
        assertEquals(1, asked.size());
        siteDown = false;
        procedure.take("Alex", another);
        assertEquals(List.of("Other"), claims);
        list(held(
                CHECK,
                "failed",
                null,
                ",'attention':{'reason':'cant_download','at':'2026-12-25T10:05:00Z'}," + "'claim':{'moderatorId':'"
                        + another.id() + "','moderatorName':'Other'}"));
        server.pass(RETRY * 3);
        assertEquals(2, asked.size());
        assertEquals(1, server.warnings.size(), server.warnings::toString);
    }

    @Test
    void whoIsHeldBeforeTheFirstQueueIsPutIntoIt() {
        list(held(CHECK, "failed", null, ",'failureCode':'other'"));
        assertEquals(List.of(), asked);
        procedure.queueStarted();
        procedure.queueStarted();
        assertEquals(List.of("broke_off"), asked);
    }

    @Test
    void aLossAfterTheTimeHadRunOutStartsATimerOnce() {
        list(held(CHECK, "waiting", "A", ",'attention':{'reason':'timed_out','at':'2026-12-25T10:05:00Z'}"));
        lose();
        server.pass(TIMER - 1);
        assertEquals(List.of(), server.consoleCommands);
        lose();
        punishedAfter(10);
    }

    @Test
    void aNewCheckEndsTheOldOne() {
        list(waiting(CHECK));
        list(waiting(CHECK), waiting(new UUID(0, 5)));
        procedure.start(
                new Started(new UUID(0, 5), "NEW", false, "url", null),
                suspect.id(),
                suspect.nick(),
                moderator,
                Release.BY_MODERATOR,
                true);
        assertEquals(List.of("released 9"), releases);
        procedure.release("Alex", moderator);
        assertEquals("released 5", releases.get(releases.size() - 1));
        list(waiting(CHECK), waiting(new UUID(0, 5)));
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void behindAProxyTheListIsAboutOnePlayer() {
        check(another, moderator, Release.BY_MODERATOR);
        update(suspect, waiting(CHECK));
        assertTrue(procedure.frozen(suspect.id()));
        update(another);
        assertTrue(procedure.frozen(suspect.id()));

        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), null, false));
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(), ends);
        assertEquals(List.of(), releases);

        server.online.add(suspect);
        procedure.appeared(suspect);
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void aBackendWithoutListsWorksAsBefore() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.update(HoldUpdate.link(HoldUpdate.Link.DOWN));
        procedure.update(HoldUpdate.link(HoldUpdate.Link.REFUSED));
        assertTrue(procedure.frozen(suspect.id()));
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
        assertEquals(List.of(CHECK), cancelled);
        assertEquals(List.of(), releases);
    }

    @Test
    void theListIsIgnoredWithoutTheProcedureOrWithApiOnly(@TempDir Path directory) throws IOException {
        create(directory, false);
        list(waiting(CHECK));
        assertFalse(procedure.checks(suspect.id()));
        create(directory, true);
        procedure.connect(null);
        list(waiting(CHECK));
        assertFalse(procedure.frozen(suspect.id()));
        assertFalse(procedure.checks(suspect.id()));
    }

    @Test
    void theChatOffersToCallAModeratorWithTheCode() {
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(1, offers(suspect));
        list(held(CHECK, "connected", null, ""));
        list(held(CHECK, "lost", "CODE", ""));
        assertEquals(2, offers(suspect));
        assertEquals(0, offers(moderator));
    }

    @Test
    void onlyTheCheckedPlayerCallsAModeratorAndOnlyOnce() {
        assertFalse(procedure.waitsForClient(suspect.id()));
        procedure.callModerator(suspect);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertTrue(procedure.waitsForClient(suspect.id()));
        assertFalse(procedure.waitsForClient(another.id()));
        assertFalse(procedure.waitsForClient(moderator.id()));
        procedure.callModerator(another);
        procedure.callModerator(moderator);
        assertEquals(List.of(), cancelled);

        procedure.callModerator(suspect);
        int received = suspect.received().size();
        procedure.callModerator(suspect);
        assertFalse(procedure.waitsForClient(suspect.id()));
        assertEquals(received, suspect.received().size());
        assertEquals(List.of(), cancelled);
    }

    @Test
    void theCallIsOfferedOnlyAfterTheDelay(@TempDir Path directory) throws IOException {
        callDelay = 5;
        create(directory, true);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(0, offers(suspect));
        assertNull(window.onCall);
        procedure.callModerator(suspect);
        server.pass(4);
        assertTrue(procedure.waitsForClient(suspect.id()));
        assertEquals(0, offers(suspect));

        server.pass(1);
        assertEquals(1, offers(suspect));
        window.onCall.accept(suspect);
        assertFalse(procedure.waitsForClient(suspect.id()));
    }

    @Test
    void theOfferDoesNotComeToARunningClientOrToAnotherCheck(@TempDir Path directory) throws IOException {
        callDelay = 5;
        create(directory, true);
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.clientStarted(suspect.id());
        server.pass(5);
        assertEquals(0, offers(suspect));

        procedure.release("Alex", moderator);
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("Alex", moderator);
        server.pass(3);
        procedure.start(
                new Started(new UUID(0, 5), "NEW", false, "url", null),
                suspect.id(),
                suspect.nick(),
                moderator,
                Release.BY_MODERATOR,
                false);
        server.pass(4);
        assertEquals(0, offers(suspect));
        server.pass(1);
        assertEquals(1, offers(suspect));
    }

    @Test
    void afterACallTheClientMayStillStart() {
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        list(held(CHECK, "connected", null, ""));
        server.pass(MODERATOR_WAIT + TIMER);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), releases);
        assertEquals(List.of(), server.consoleCommands);
        list(held(CHECK, "lost", "CODE", ""));
        assertTrue(procedure.waitsForClient(suspect.id()));
    }

    @Test
    void whoCalledIsNotPunishedForTheTimeAndTheCheckEndsWithTheWait() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.callModerator(suspect);
        server.pass(MODERATOR_WAIT);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CHECK), cancelled);
    }

    @Test
    void aClientLostRightAfterACallDidStart() {
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        list(held(CHECK, "lost", "CODE", ""));
        assertTrue(procedure.waitsForClient(suspect.id()));
        server.pass(MODERATOR_WAIT);
        assertEquals(List.of(), releases);
    }

    @Test
    void anotherServerDoesNotStartTheDelayAnew(@TempDir Path directory) throws IOException {
        callDelay = 5;
        create(directory, true);
        list(waiting(CHECK));
        assertEquals(1, offers(suspect));
    }

    @Test
    void whoseClientRunsUnheardIsNotReleasedAfterACall() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.callModerator(suspect);
        status = "{'status':'connected','connectedAt':'2026-12-25T10:00:00Z'}";
        server.pass(MODERATOR_WAIT * 2);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), cancelled);
    }

    @Test
    void aClientThatFailsAfterACallCallsAgain() {
        procedure.queueStarted();
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        server.pass(MODERATOR_WAIT - 1);
        list(held(CHECK, "failed", null, ",'failureCode':'check_collect_failed'"));
        assertEquals(List.of("cant_download", "broke_off"), asked);
        server.pass(MODERATOR_WAIT - 1);
        assertEquals(List.of(), releases);
        server.pass(1);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void whoCalledBeforeARestartStillWaitsForAModerator() {
        list(held(CHECK, "waiting", "A", ",'attention':{'reason':'cant_download','at':'2026-12-25T10:05:00Z'}"));
        assertEquals(0, window.shown);
        server.pass(MODERATOR_WAIT);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void aStartedClientEndsTheOffer() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.clientStarted(suspect.id());
        procedure.callModerator(suspect);
        assertFalse(procedure.waitsForClient(suspect.id()));
        assertEquals(List.of(), cancelled);
    }

    @Test
    void aReleaseIsSentUntilTheBackendTakesIt() {
        list(waiting(CHECK));
        siteDown = true;
        procedure.release("Alex", moderator);
        list();
        siteDown = false;
        server.pass(30);
        assertEquals(List.of("released 9", "released 9"), releases);
    }

    @Test
    void aReleaseThatIsNotTakenIsInTheLogOnce() {
        siteDown = true;
        list(waiting(CHECK));
        procedure.release("Alex", moderator);
        server.pass(RETRY * 3);
        assertEquals(4, releases.size());
        assertEquals(1, server.warnings.size(), server.warnings::toString);
    }

    @Test
    void whereThePlayerIsNotKnownIsInTheLogOnce() {
        update(suspect, waiting(CHECK));
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        siteDown = true;
        server.pass(TIMER + RETRY * 3);
        assertEquals(1, server.warnings.size(), server.warnings::toString);
    }

    @Test
    void aReloadKeepsTheReleaseThatWasNotSent(@TempDir Path directory) throws IOException {
        list(waiting(CHECK));
        siteDown = true;
        procedure.release("Alex", moderator);
        siteDown = false;
        Procedure old = procedure;
        create(directory, true);
        assertEquals(1, releases.size());
        procedure.takeOver(old);
        procedure.connect(site);
        assertEquals(2, releases.size());
        list(waiting(CHECK));
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void theSameCheckStartedAgainIsHeldAnew() {
        list(waiting(CHECK));
        siteDown = true;
        procedure.release("Alex", moderator);
        siteDown = false;
        check(suspect, moderator, Release.BY_MODERATOR);
        list(waiting(CHECK));
        server.pass(30);
        assertEquals(List.of("released 9"), releases);
        assertTrue(procedure.frozen(suspect.id()));
    }

    @Test
    void holdIsAskedForOnlyOnceAListHasCome() {
        assertFalse(procedure.holds());
        check(suspect, moderator, Release.BY_MODERATOR);
        list();
        assertTrue(procedure.holds());
        procedure.release("Alex", moderator);
        assertEquals(List.of(CHECK), cancelled);
        assertEquals(List.of(), releases);
    }

    @Test
    void whoWaitedForAModeratorBeforeARestartWaitsAgain() {
        list(held(CHECK, "failed", null, ",'failureCode':'check_cancelled'"));
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(0, window.shown);
        server.pass(MODERATOR_WAIT);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void theCodeRunningOutDoesNotSaveALostClient() {
        list(held(CHECK, "connected", null, ""));
        list(held(CHECK, "lost", "CODE", ""));
        list(held(CHECK, "failed", null, ""));
        status = "{'status':'expired','connectedAt':'2026-12-25T10:00:00Z'}";
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aClientMayComeBackAfterAFailure() {
        list(waiting(CHECK));
        list(held(CHECK, "failed", null, ",'failureCode':'check_no_game'"));
        list(held(CHECK, "connected", null, ""));
        server.pass(TIMER * 2);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), releases);
    }

    @Test
    void aFailureOfARunningClientCallsAModeratorOnce() {
        for (String failure : List.of(
                "", ",'failureCode':'check_no_game'", ",'failureCode':'check_cancelled'", ",'failureCode':'other'")) {
            releases.clear();
            list(held(CHECK, "connected", null, ""));
            assertTrue(procedure.frozen(suspect.id()), failure);
            server.pass(MODERATOR_WAIT * 2);
            list(held(CHECK, "failed", null, failure));
            server.pass(MODERATOR_WAIT - 1);
            assertEquals(List.of(), releases, failure);
            server.pass(1);
            assertEquals(List.of("no_moderator 9"), releases, failure);
            list();
        }
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void whoIsTakenByAModeratorIsNotCalledFor() {
        list(waiting(CHECK));
        window.onCall.accept(suspect);
        procedure.take("Alex", moderator);
        list(held(CHECK, "failed", null, ",'failureCode':'check_cancelled'"));
        server.pass(MODERATOR_WAIT * 2);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of(), releases);
    }

    @Test
    void afterARestartEveryFailureCallsAModerator() {
        list(held(CHECK, "failed", null, ",'failureCode':'check_collect_failed'"));
        assertTrue(procedure.frozen(suspect.id()));
        server.pass(MODERATOR_WAIT);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void theCodeRunningOutBeforeTheStartKeepsTheTimer() {
        list(waiting(CHECK));
        list(held(CHECK, "failed", null, ""));
        status = "{'status':'expired'}";
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void theSameCheckAskedForAgainKeepsTheTimerOfALostClient() {
        list(held(CHECK, "connected", null, ""));
        list(held(CHECK, "lost", "CODE", ""));
        server.pass(TIMER - 1);
        procedure.start(
                new Started(CHECK, null, true, "url", null),
                suspect.id(),
                suspect.nick(),
                moderator,
                Release.BY_MODERATOR,
                true);
        assertTrue(procedure.waitsForClient(suspect.id()));
        server.pass(1);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aLostClientWithoutACodeGoesOnWithTheOldOne() {
        list();
        check(suspect, moderator, Release.BY_MODERATOR);
        list(held(CHECK, "connected", null, ""));
        assertFalse(procedure.waitsForClient(suspect.id()));
        list(held(CHECK, "lost", null, ""));
        assertTrue(procedure.waitsForClient(suspect.id()));
    }

    @Test
    void aLostClientWithoutAnyCodeNeedsAModerator() {
        list(held(CHECK, "lost", null, ""));
        assertFalse(procedure.waitsForClient(suspect.id()));
        server.pass(MODERATOR_WAIT);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of("no_moderator 9"), releases);
    }

    @Test
    void theLatestOfTwoChecksHolds() {
        HeldCheck old = waiting(CHECK);
        HeldCheck late = new HeldCheck(
                new UUID(0, 5),
                "Alex",
                suspect.id(),
                "mod-17",
                null,
                "2026-12-25T11:00:00Z",
                "url",
                "NEW",
                HeldCheck.Client.WAITING,
                null,
                null,
                null,
                null,
                null,
                false);
        list(late, old);
        assertTrue(procedure.frozen(suspect.id()));
        assertEquals(List.of("released 9"), releases);
        // mod-17 is nobody here, so any moderator may end it
        procedure.release("Alex", moderator);
        assertEquals("released 5", releases.get(1));
    }

    @Test
    void theServerThatThePlayerLeftDoesNotPunish() {
        update(suspect, waiting(CHECK));
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        siteDown = true;
        server.pass(TIMER + 5);
        siteDown = false;
        elsewhere = true;
        server.pass(30);
        assertFalse(procedure.checks(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), releases);
    }

    @Test
    void theOldTimerIsSilentOnceThePlayerIsBack() {
        update(suspect, waiting(CHECK));
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        siteDown = true;
        server.pass(TIMER);
        siteDown = false;
        server.online.add(suspect);
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(waiting(CHECK)), true));
        int received = moderator.received().size();
        server.pass(RETRY);
        assertEquals(received, moderator.received().size());
        assertTrue(procedure.frozen(suspect.id()));
    }

    @Test
    void behindAProxyARefusalIsAboutOnePlayer() {
        update(suspect, waiting(CHECK));
        check(another, moderator, Release.BY_MODERATOR);
        procedure.update(new HoldUpdate(HoldUpdate.Link.REFUSED, suspect.id(), null, false));
        assertFalse(procedure.frozen(suspect.id()));
        assertTrue(procedure.frozen(another.id()));
        procedure.update(new HoldUpdate(HoldUpdate.Link.REFUSED, another.id(), null, false));
        assertFalse(procedure.frozen(another.id()));
    }

    @Test
    void aListAboutOnePlayerDoesNotHoldAnother() {
        update(another, waiting(CHECK));
        assertFalse(procedure.frozen(suspect.id()));
        assertFalse(procedure.frozen(another.id()));
    }

    @Test
    void aListAboutOnePlayerDoesNotLookAtEverybody() {
        server.listed = 0;
        update(suspect);
        assertEquals(0, server.listed);
        list();
        assertEquals(0, server.listed);
    }

    @Test
    void theBarIsDrawnAnewOnlyWhenItChanges() {
        check(suspect, moderator, Release.BY_MODERATOR);
        int before = server.barUpdates;
        server.pass(3);
        assertEquals(before + 3, server.barUpdates);
        procedure.clientStarted(suspect.id());
        server.pass(5);
        assertEquals(before + 4, server.barUpdates);
    }

    @Test
    void wordOfAMoveFreesNobodyWhoIsHere() {
        update(suspect, waiting(CHECK));
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), null, false));
        server.pass(5);
        assertTrue(procedure.frozen(suspect.id()));
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void whoLeftTheNetworkIsStillPunished() {
        update(suspect, waiting(CHECK));
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        server.pass(TIMER);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void wordOfAMoveMayComeBeforeTheQuit() {
        update(suspect, waiting(CHECK));
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), null, false));
        assertTrue(procedure.frozen(suspect.id()));
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        server.pass(1);
        assertFalse(procedure.checks(suspect.id()));
    }

    @Test
    void whoComesBackFromAnotherServerGetsANewTimer() {
        update(suspect, waiting(CHECK));
        server.pass(TIMER - 1);
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(waiting(CHECK)), true));
        server.pass(TIMER - 1);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(suspect.id()));

        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(), true));
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void whoQuitsIsPunishedAndTheCheckEnds() {
        list(held(CHECK, "connected", null, ""));
        quit();
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
        assertEquals(List.of("left 9"), releases);

        list(held(CHECK, "connected", null, ""));
        server.online.add(suspect);
        procedure.appeared(suspect);
        server.pass(TIMER * 2);
        assertFalse(procedure.frozen(suspect.id()));
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void aQuitWhileTheSiteIsDownIsPunishedAtOnce() {
        list(waiting(CHECK));
        siteDown = true;
        procedure.update(HoldUpdate.link(HoldUpdate.Link.DOWN));
        quit();
        assertEquals(1, server.consoleCommands.size());
        siteDown = false;
        server.pass(RETRY);
        assertEquals(List.of("left 9", "left 9"), releases);
    }

    @Test
    void whoIsStillHeldAfterSendingTheFilesIsPunished() {
        list(held(CHECK, "done", null, ""));
        assertTrue(procedure.frozen(suspect.id()));
        quit();
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
        assertEquals(List.of("left 9"), releases);
    }

    @Test
    void aBanByIpIsABanToo() {
        list(waiting(CHECK));
        server.bannedAddresses.add(suspect.id());
        kick("You have been IP banned");
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void aKickIsAQuit() {
        list(waiting(CHECK));
        kick("Kicked for spamming");
        assertTrue(received(moderator).contains("Alex was kicked during the check: Kicked for spamming"));
        server.pass(2);
        assertEquals(List.of(), server.consoleCommands, "a ban may be written after its kick");
        server.pass(1);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
        assertFalse(procedure.checks(suspect.id()));
    }

    @Test
    void whoComesBackRightAfterAKickHasQuitToo() {
        list(waiting(CHECK));
        kick("Kicked for spamming");
        server.online.add(suspect);
        procedure.appeared(suspect);
        server.pass(3);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void aBanWrittenAfterItsKickIsNotRepeated() {
        list(waiting(CHECK));
        kick("Banned");
        server.pass(1);
        server.banned.add(suspect.id());
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void theWordOfTheProxyDoesNotOvertakeTheBan() {
        list(waiting(CHECK));
        kick("Banned");
        procedure.update(HoldUpdate.quit(suspect.id()));
        server.pass(1);
        server.banned.add(suspect.id());
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void whoIsKickedToAnotherServerThatHoldsThemHasNotQuit() {
        list(waiting(CHECK));
        kick("Restart");
        procedure.update(HoldUpdate.moved(suspect.id()));
        server.pass(5);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), ends);
    }

    @Test
    void aServerThatStopsPunishesNobodyForItsKicks() {
        list(waiting(CHECK));
        kick("Server is restarting");
        procedure.stop();
        server.pass(10);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aBanOfTheServerItselfEndsTheCheckWithoutASecondBan(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        check(suspect, moderator, Release.BY_MODERATOR);
        server.banned.add(suspect.id());
        server.online.remove(suspect);
        procedure.left(suspect, "Banned", false);
        server.pass(TIMER);
        assertEquals(List.of(CHECK), cancelled);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aBanOfTheServerRightAfterAQuitIsNotRepeated(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        crowd(10);
        check(suspect, moderator, Release.BY_MODERATOR);
        quit();
        server.banned.add(suspect.id());
        server.pass(TIMER);
        assertEquals(List.of(CHECK), cancelled);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aQuitWaitsUntilTheBansAreKnown(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        crowd(10);
        check(suspect, moderator, Release.BY_MODERATOR);
        server.bansUnknown = true;
        quit();
        server.pass(50);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(1, server.warnings.size(), server.warnings::toString);
        server.bansUnknown = false;
        server.pass(30);
        assertEquals(1, server.consoleCommands.size());
        server.pass(60);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void aKickStaysAKickWhileTheBansAreUnknown(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        check(suspect, moderator, Release.BY_MODERATOR);
        server.bansUnknown = true;
        server.online.remove(suspect);
        procedure.left(suspect, "Banned", false);
        assertEquals(List.of(), cancelled);
        assertTrue(procedure.checks(suspect.id()));
    }

    @Test
    void whoIsBannedAlreadyIsNotPunishedWhenTheTimeRunsOut() {
        check(suspect, moderator, Release.BY_MODERATOR);
        server.banned.add(suspect.id());
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.TIMED_OUT), ends);
    }

    @Test
    void theTimeoutWaitsUntilTheBansAreKnown() {
        check(suspect, moderator, Release.BY_MODERATOR);
        server.bansUnknown = true;
        server.pass(TIMER + 40);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.checks(suspect.id()));
        assertEquals(1, server.warnings.size(), server.warnings::toString);
        server.bansUnknown = false;
        server.pass(30);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void whoReturnsToAnotherServerIsAnnouncedThere() {
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(waiting(CHECK)), true));
        assertTrue(received(moderator).contains("Alex is back on the server"));
    }

    @Test
    void aQuitPunishedBeforeARestartIsNotPunishedAgain(@TempDir Path directory) throws IOException {
        list(waiting(CHECK));
        siteDown = true;
        quit();
        procedure.stop();
        create(directory, true);
        server.online.remove(suspect);
        siteDown = false;
        list(waiting(CHECK));
        server.pass(TIMER * 2);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void aStoppedServerPunishesNobody() {
        list(waiting(CHECK));
        procedure.stop();
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), releases);
    }

    @Test
    void theProxyTellsOfAQuitOnce() {
        update(suspect, waiting(CHECK));
        HoldUpdate word = new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), null, false, true);
        // before the quit from this server
        procedure.update(word);
        assertEquals(List.of(), server.consoleCommands);
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        assertEquals(List.of(), server.consoleCommands);
        server.pass(1);
        procedure.update(word);
        server.pass(3);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of("left 9"), releases);
    }

    @Test
    void whoQuitUnnoticedIsPunishedOnTheReturn() {
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(waiting(CHECK)), true, true));
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of("left 9"), releases);
        assertFalse(procedure.frozen(suspect.id()));
    }

    @Test
    void anUnsafeNickIsNotPutIntoTheQuitCommands() {
        FakePlayer unsafe = new FakePlayer(7, "Al ex");
        server.online.add(unsafe);
        check(unsafe, moderator, Release.BY_MODERATOR);
        server.online.remove(unsafe);
        procedure.left(unsafe, null, true);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), ends);
        long told = moderator.received().size();
        procedure.update(HoldUpdate.quit(unsafe.id()));
        server.pass(3);
        assertEquals(told, moderator.received().size(), "the moderators hear of it once");

        server.online.add(unsafe);
        procedure.appeared(unsafe);
        assertTrue(procedure.frozen(unsafe.id()));
        procedure.release(unsafe.nick(), moderator);
        assertEquals(List.of(CheckEndEvent.Reason.RELEASED), ends);
    }

    @Test
    void aBannedPlayerWithAnUnsafeNickIsNotKept() {
        FakePlayer unsafe = new FakePlayer(7, "Al ex");
        server.online.add(unsafe);
        check(unsafe, moderator, Release.BY_MODERATOR);
        server.banned.add(unsafe.id());
        server.online.remove(unsafe);
        procedure.left(unsafe, null, true);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void behindAProxyAQuitIsPunishedSecondsLaterAndOnce(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(held(CHECK, "connected", null, ""));
        quit();
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends, "the check ends at once");
        assertEquals(List.of("left 9"), releases);
        server.online.add(suspect);
        procedure.appeared(suspect);
        assertFalse(procedure.frozen(suspect.id()));
        server.pass(2);
        assertEquals(List.of(), server.consoleCommands);
        server.pass(1);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        server.pass(TIMER * 2);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void theQuitCommandReachesTheConsoleUnchanged(@TempDir Path directory) throws IOException {
        quitCommand = "ipban <player> --sender=&cCheatHunter 30d 1.1 (Выход из игры) mod <moderator>";
        behindProxy(directory);
        list(waiting(CHECK));
        server.online.remove(moderator);
        server.online.add(new FakePlayer(4, "Third"));
        quit();
        server.pass(3);
        assertEquals(
                List.of("ipban Alex --sender=&cCheatHunter 30d 1.1 (Выход из игры) mod Mod"), server.consoleCommands);
    }

    @Test
    void theModeratorWhoTookTheCheckIsNamed(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(held(CHECK, "waiting", "CODE", ",'claim':{'moderatorId':'x','moderatorName':'Taker'}"));
        quit();
        server.pass(3);
        assertEquals(List.of("quit Alex by Taker " + CHECK), server.consoleCommands);
    }

    @Test
    void anUnknownModeratorIsAQuestionMark(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(held(CHECK, "waiting", "CODE", ",'claim':{'moderatorId':'x','moderatorName':'a b; op me'}"));
        quit();
        server.pass(3);
        assertEquals(List.of("quit Alex by ? " + CHECK), server.consoleCommands);
    }

    @Test
    void behindAProxyAnUnsafeNickIsNotPutIntoTheCommands(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        FakePlayer unsafe = new FakePlayer(7, "@a");
        server.online.add(unsafe);
        check(unsafe, moderator, Release.BY_MODERATOR);
        server.online.remove(unsafe);
        procedure.left(unsafe, null, true);
        server.pass(3);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(), ends);
    }

    @Test
    void whoWaitsForAModeratorIsPunishedForAQuitToo(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        procedure.callModerator(suspect);
        quit();
        server.pass(3);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void whoQuitsTogetherWithOthersIsPunished(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        crowd(10);
        list(waiting(CHECK));
        for (int id = 100; id < 105; id++) {
            leave(id);
        }
        quit();
        for (int id = 105; id < 110; id++) {
            leave(id);
        }
        server.pass(3);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void whoIsAloneOnTheServerIsPunishedForAQuit(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        server.online.removeAll(List.of(moderator, another));
        quit();
        server.pass(3);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void behindAProxyAKickIsAQuit(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        kick("Kicked for spamming");
        server.pass(3);
        assertEquals(1, server.consoleCommands.size());
    }

    @Test
    void aStopWithinTheSecondsPunishesNobody(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        quit();
        procedure.stop();
        server.pass(10);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aBanByHandWithinTheSecondsIsNotDoubled(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        quit();
        server.pass(2);
        server.banned.add(suspect.id());
        server.pass(TIMER);
        assertEquals(List.of(), server.consoleCommands);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aCheckThatIsOverIsNotPunished(boolean proxy, @TempDir Path directory) throws IOException {
        if (proxy) {
            behindProxy(directory);
        }
        for (String over : List.of("check_cancelled", "check_device_cooldown")) {
            check(suspect, moderator, Release.BY_MODERATOR);
            status = "{'status':'failed','failureCode':'" + over + "'}";
            quit();
            server.pass(3);
            server.online.add(suspect);
            procedure.appeared(suspect);
        }
        check(suspect, null, Release.AFTER_UPLOAD);
        status = "{'status':'submitted'}";
        quit();
        server.pass(3);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void behindAProxyWhoIsStillHeldAfterSendingTheFilesIsPunished(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        check(suspect, moderator, Release.BY_MODERATOR);
        status = "{'status':'submitted'}";
        quit();
        server.pass(3);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void whoWasReleasedMayLeave(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("Alex", moderator);
        quit();
        server.pass(JUST_AFTER);
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void behindAProxyAQuitIsPunishedOnceWhileTheSiteDoesNotAnswer(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        status = null;
        siteDown = true;
        quit();
        server.pass(3);
        List<String> once = List.of("quit Alex by Mod " + CHECK);
        assertEquals(once, server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);

        status = "{'status':'created'}";
        siteDown = false;
        list(waiting(CHECK));
        server.online.add(suspect);
        procedure.appeared(suspect);
        assertFalse(procedure.frozen(suspect.id()));
        quit();
        server.pass(TIMER * 2);
        assertEquals(once, server.consoleCommands);
    }

    @Test
    void behindAProxyAQuitWithoutTheLinkIsPunishedOnce(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        list(waiting(CHECK));
        siteDown = true;
        procedure.update(HoldUpdate.link(HoldUpdate.Link.DOWN));
        quit();
        server.pass(3);
        siteDown = false;
        list(waiting(CHECK));
        server.pass(TIMER * 2);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void behindAProxyWhoQuitsBeforeTheCodeIsNotPunished(@TempDir Path directory) throws IOException {
        behindProxy(directory);
        quit();
        check(suspect, moderator, Release.BY_MODERATOR);
        server.pass(JUST_AFTER);
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    private void behindProxy(Path directory) throws IOException {
        behindProxy = true;
        server.online.clear();
        create(directory, true);
    }

    private void crowd(int size) {
        for (int i = 0; i < size; i++) {
            server.online.add(new FakePlayer(100 + i, "Player" + i));
        }
    }

    private void leave(long id) {
        leave(server.player(new UUID(0, id)));
    }

    private void leave(ServerPlayer player) {
        server.online.remove(player);
        procedure.left(player, null, true);
    }

    private static String received(FakePlayer player) {
        return player.received().stream().map(message -> text(message)).collect(Collectors.joining("\n"));
    }

    private static String text(Component message) {
        String own = message instanceof TextComponent literal ? literal.content() : "";
        return own + message.children().stream().map(ProcedureTest::text).collect(Collectors.joining());
    }

    @Test
    void theSiteKnowsBeforeThePluginThatAnAutomaticCheckIsOver() {
        check(suspect, null, Release.AFTER_UPLOAD);
        status = "{'status':'submitted'}";
        quit();
        assertEquals(List.of(), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void whoQuitsBeforeTheCheckStartsIsPunishedWhenItDoes() {
        quit();
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
        assertFalse(procedure.checks(suspect.id()));
    }

    @Test
    void theTimerOfAnEarlierQuitDoesNotForgetTheNextOne() {
        quit();
        server.pass(10);
        server.online.add(suspect);
        procedure.appeared(suspect);
        quit();
        server.pass(10);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertEquals(List.of("quit Alex by Mod " + CHECK), server.consoleCommands);
    }

    @Test
    void anOldQuitIsForgotten() {
        quit();
        server.online.add(suspect);
        procedure.appeared(suspect);
        server.online.remove(suspect);
        procedure.left(suspect, null, false);
        check(suspect, moderator, Release.BY_MODERATOR);
        assertTrue(procedure.checks(suspect.id()));
        assertEquals(List.of(), server.consoleCommands);
    }

    @Test
    void aFailedCommandDoesNotKeepTheCheck() {
        list(waiting(CHECK));
        server.commandsFail = true;
        quit();
        assertEquals(List.of("left 9"), releases);
        assertEquals(List.of(CheckEndEvent.Reason.LEFT), ends);
    }

    @Test
    void aMissingCommandIsReportedToModerators() {
        list(waiting(CHECK));
        server.noSuchCommand = true;
        quit();
        assertTrue(received(moderator).contains("command did not work: quit Alex by Mod " + CHECK));
        assertEquals(List.of("left 9"), releases);
    }

    @Test
    void aTimeoutIsNotPunishedWhileTheSiteDoesNotAnswer() {
        list(waiting(CHECK));
        status = null;
        server.pass(TIMER * 3);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(suspect.id()));

        status = "{'status':'created'}";
        server.pass(RETRY);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    @Test
    void aTimeoutIsNotPunishedAfterTheClientHasStarted() {
        for (Runnable started : List.<Runnable>of(
                () -> list(held(CHECK, "connected", null, "")),
                () -> list(held(CHECK, "done", null, "")),
                () -> procedure.clientStarted(suspect.id()),
                () -> status = "{'status':'created','connectedAt':'2026-12-25T10:00:00Z'}",
                () -> status = "{'status':'submitted'}",
                () -> status = "{'status':'archived'}")) {
            status = "{'status':'created'}";
            list(waiting(CHECK));
            server.pass(TIMER - 1);
            started.run();
            server.pass(TIMER * 3);
            assertEquals(List.of(), server.consoleCommands);
            assertTrue(procedure.frozen(suspect.id()));
            list();
        }
    }

    @Test
    void aTimeoutIsNotPunishedOnceAModeratorIsNeeded() {
        for (Runnable called : List.<Runnable>of(
                () -> window.onCall.accept(suspect),
                () -> {
                    window.onCall.accept(suspect);
                    procedure.take("Alex", moderator);
                },
                () -> list(held(CHECK, "failed", null, ",'failureCode':'other'")))) {
            list(waiting(CHECK));
            server.pass(TIMER - 1);
            called.run();
            server.pass(TIMER * 3);
            assertEquals(List.of(), server.consoleCommands);
            releases.clear();
            list();
        }
    }

    @Test
    void aLostClientGoesOnWithTheTimeThatWasLeft(@TempDir Path directory) throws IOException {
        withTimer(directory, 420);
        server.pass(100);
        lose();
        punishedAfter(320);
    }

    @Test
    void anotherServerDoesNotGiveTheWholeTimeAnew(@TempDir Path directory) throws IOException {
        timer = 420;
        create(directory, true);
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, suspect.id(), List.of(waiting(CHECK)), true));
        punishedAfter(120);
    }

    @Test
    void theFirstLossLeavesTimeToOpenTheProgram(@TempDir Path directory) throws IOException {
        withTimer(directory, 420);
        server.pass(400);
        lose();
        punishedAfter(120);
    }

    @Test
    void theNextLossDoesNot(@TempDir Path directory) throws IOException {
        withTimer(directory, 420);
        server.pass(400);
        lose();
        server.pass(50);
        lose();
        server.pass(69);
        lose();
        punishedAfter(10);
    }

    @Test
    void theAddedTimeIsKeptAfterALoss(@TempDir Path directory) throws IOException {
        withTimer(directory, 420);
        server.pass(300);
        procedure.changeTimer("Alex", moderator, countdown -> countdown.add(180));
        lose();
        punishedAfter(300);
    }

    @Test
    void withoutATimeLimitALossStartsNoTimer(@TempDir Path directory) throws IOException {
        withTimer(directory, 0);
        lose();
        server.pass(10_000);
        assertEquals(List.of(), server.consoleCommands);
        assertTrue(procedure.frozen(suspect.id()));
    }

    private void withTimer(Path directory, int seconds) throws IOException {
        timer = seconds;
        create(directory, true);
        list(waiting(CHECK));
    }

    private void lose() {
        list(held(CHECK, "connected", null, ""));
        server.pass(1000);
        list(held(CHECK, "lost", "CODE", ""));
    }

    private void punishedAfter(int seconds) {
        server.pass(seconds - 1);
        assertEquals(List.of(), server.consoleCommands);
        server.pass(1);
        assertEquals(List.of("ban Alex by Mod"), server.consoleCommands);
    }

    private void kick(String reason) {
        server.online.remove(suspect);
        procedure.left(suspect, reason, false);
    }

    private void quit() {
        server.online.remove(suspect);
        procedure.left(suspect, null, true);
    }

    private static long offers(FakePlayer player) {
        ClickEvent click = ClickEvent.runCommand("/" + Procedure.CALL_COMMAND);
        return player.received().stream()
                .filter(line -> click.equals(line.clickEvent()))
                .count();
    }

    private void list(HeldCheck... checks) {
        procedure.update(HoldUpdate.list(List.of(checks)));
    }

    private void update(FakePlayer player, HeldCheck... checks) {
        procedure.update(new HoldUpdate(HoldUpdate.Link.UP, player.id(), List.of(checks), false));
    }

    private HeldCheck waiting(UUID check) {
        return held(check, "waiting", "CODE", "");
    }

    private HeldCheck held(UUID check, String client, String code, String more) {
        String json = "{'checkId':'%s','playerNick':'Alex','playerUuid':'%s','moderatorId':'%s','moderatorName':'Mod',"
                + "'createdAt':'2026-12-25T10:00:00Z','url':'url','client':'%s'%s%s}";
        return new Gson()
                .fromJson(
                        json.formatted(
                                check,
                                suspect.id(),
                                moderator.id(),
                                client,
                                code == null ? "" : ",'code':'" + code + "'",
                                more),
                        HeldCheck.class);
    }

    private void release() {
        check(suspect, moderator, Release.BY_MODERATOR);
        procedure.release("Alex", moderator);
    }

    private long notTaken() {
        return moderator.received().stream()
                .filter(text -> FakePlayer.plain(text).contains("could not be teleported"))
                .count();
    }

    private static String lastLink(FakePlayer player) {
        return player.received().get(player.received().size() - 1).clickEvent().value();
    }

    private void check(FakePlayer player, FakePlayer asker, Release release) {
        procedure.start(
                new Started(CHECK, "CODE", false, "url", null),
                player.id(),
                player.nick(),
                asker,
                release,
                procedure.holds());
    }

    private record Started(UUID id, String code, boolean repeated, String url, CompletableFuture<Verdict> verdict)
            implements StartedCheck {}

    private static class FakeWindow implements CheckWindow {
        private Consumer<ServerPlayer> onCall;
        private Consumer<ServerPlayer> onConfess;
        private Consumer<ServerPlayer> onWalk;
        private Consumer<ServerPlayer> onBack;
        private int shown;
        private int closed;

        @Override
        public void show(
                ServerPlayer player,
                String code,
                Consumer<ServerPlayer> onCall,
                Consumer<ServerPlayer> onConfess,
                Consumer<ServerPlayer> onBack) {
            this.onCall = onCall;
            this.onConfess = onConfess;
            this.onBack = onBack;
            shown++;
        }

        @Override
        public void close(ServerPlayer player) {
            closed++;
        }

        @Override
        public void onWalk(Consumer<ServerPlayer> action) {
            onWalk = action;
        }
    }

    private static class FakePlace implements HoldingPlace {
        private CompletableFuture<Boolean> teleport = CompletableFuture.completedFuture(true);
        private boolean saved;
        private int returned;

        @Override
        public CompletableFuture<Boolean> takeAway(ServerPlayer player) {
            saved = true;
            return teleport;
        }

        @Override
        public boolean canGiveBack(ServerPlayer player) {
            return saved;
        }

        @Override
        public void giveBack(ServerPlayer player) {
            returned++;
            saved = false;
        }

        @Override
        public void forget(ServerPlayer player) {
            saved = false;
        }
    }
}
