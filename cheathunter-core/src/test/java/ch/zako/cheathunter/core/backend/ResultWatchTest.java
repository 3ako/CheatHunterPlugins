package ch.zako.cheathunter.core.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheckResultEvent;
import ch.zako.cheathunter.api.event.CheckResultEvent.Verdict;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.backend.message.CreatedCheck;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.event.EventBus;
import com.google.gson.Gson;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class ResultWatchTest {
    private final List<Verdict> verdicts = new ArrayList<>();
    private final List<UUID> uploads = new ArrayList<>();
    private final List<String> recent = new ArrayList<>();
    private int asked;

    @Test
    void theVerdictComesOnceAfterTheUpload() {
        run(
                "{'status':'connected','open':true}",
                "{'status':'submitted'}",
                "{'status':'submitted','verdict':'review','rechecking':true}",
                "{'status':'submitted','verdict':'banned'}",
                "{'status':'submitted','verdict':'clean'}");
        assertEquals(List.of(Verdict.BANNED), verdicts);
        assertEquals(3, uploads.size());
        assertEquals(4, asked);
    }

    @Test
    void aCheckOverWithoutDataHasNoVerdict() {
        run("{'status':'failed','open':false,'failureCode':'check_cancelled'}");
        run("{'status':'expired','open':false}");
        assertEquals(List.of(Verdict.NO_DATA, Verdict.NO_DATA), verdicts);
    }

    @Test
    void aRecentlyCheckedPcIsNotMistakenForNoData() {
        run("{'status':'failed','open':false,'failureCode':'check_device_cooldown','earlierUrl':'https://site/1'}");
        assertEquals(List.of(Verdict.PC_RECENTLY_CHECKED), verdicts);
        assertEquals(List.of("https://site/1"), recent);
    }

    @Test
    void aFailureThePlayerCanRetryIsNotTheEnd() {
        run(
                "{'status':'failed','open':false,'failureCode':'check_no_game'}",
                "{'status':'failed','open':true}",
                "{'status':'archived','verdict':'clean'}");
        assertEquals(List.of(Verdict.CLEAN), verdicts);
    }

    @Test
    void everyCallerGetsTheVerdictOfTheSameCheck() {
        ResultWatch watch = new ResultWatch(
                id -> CompletableFuture.completedFuture(
                        new Gson().fromJson("{'status':'submitted','verdict':'banned'}", CheckStatus.class)),
                new EventBus());
        StartedCheck cancelled = add(watch);
        StartedCheck repeated = add(watch);
        cancelled.verdict().cancel(false);
        watch.tick(
                System.nanoTime() + Duration.ofSeconds(11).toNanos(),
                Runnable::run,
                uploads::add,
                (id, earlier) -> recent.add(earlier));
        assertEquals(Verdict.BANNED, repeated.verdict().getNow(null));
    }

    @Test
    void afterTheUploadTheBackendIsAskedLessOften() {
        long now = System.nanoTime();
        List<String> answers = new ArrayList<>(List.of("{'status':'connected','open':true}"));
        ResultWatch watch = new ResultWatch(
                id -> {
                    asked++;
                    return CompletableFuture.completedFuture(new Gson().fromJson(answers.get(0), CheckStatus.class));
                },
                new EventBus());
        add(watch);
        for (int second = 1; second <= 35; second++) {
            tick(watch, now, second);
        }
        assertEquals(3, asked);
        answers.set(0, "{'status':'submitted'}");
        for (int second = 36; second <= 170; second++) {
            tick(watch, now, second);
        }
        assertEquals(6, asked);
    }

    private void tick(ResultWatch watch, long start, int second) {
        watch.tick(start + Duration.ofSeconds(second).toNanos(), Runnable::run, uploads::add, (id, earlier) -> {});
    }

    @Test
    void theResultHasTheNicksButNotThePlayersOfTheServer() {
        record Online(UUID id, String nick) implements PlatformPlayer {}
        EventBus events = new EventBus();
        List<PlatformPlayer> players = new ArrayList<>();
        events.subscribe(CheckResultEvent.class, event -> players.addAll(List.of(event.player(), event.moderator())));
        ResultWatch watch = new ResultWatch(
                id -> CompletableFuture.completedFuture(
                        new Gson().fromJson("{'status':'submitted','verdict':'clean'}", CheckStatus.class)),
                events);
        watch.add(
                new CreatedCheck(new UUID(1, 2), "CODE", false, "url"),
                new Online(new UUID(3, 4), "Alex"),
                new Online(new UUID(5, 6), "Mod"));
        tick(watch, System.nanoTime(), 11);
        assertEquals(List.of(new BasicPlayer(new UUID(3, 4), "Alex"), new BasicPlayer(new UUID(5, 6), "Mod")), players);
    }

    private static StartedCheck add(ResultWatch watch) {
        return watch.add(
                new CreatedCheck(new UUID(1, 2), "CODE", false, "url"), new BasicPlayer(new UUID(3, 4), "Alex"), null);
    }

    private void run(String... answers) {
        asked = 0;
        EventBus events = new EventBus();
        events.subscribe(CheckResultEvent.class, event -> verdicts.add(event.verdict()));
        ResultWatch watch = new ResultWatch(
                id -> CompletableFuture.completedFuture(new Gson().fromJson(answers[asked++], CheckStatus.class)),
                events);
        add(watch);
        long now = System.nanoTime();
        for (int i = 1; i <= answers.length; i++) {
            watch.tick(
                    now + Duration.ofSeconds(61L * i).toNanos(),
                    Runnable::run,
                    uploads::add,
                    (id, earlier) -> recent.add(earlier));
        }
    }
}
