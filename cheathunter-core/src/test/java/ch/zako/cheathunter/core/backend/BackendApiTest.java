package ch.zako.cheathunter.core.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.RecentlyCheckedException;
import ch.zako.cheathunter.core.backend.BackendApi.RefusedException;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.event.EventBus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

class BackendApiTest {
    @Test
    void removalTellsWhetherAnythingWasDone() {
        assertTrue(remove(new Reply(200, "{}")).join());
        assertFalse(remove(new Reply(204, "")).join());
        assertTrue(remove(new Reply(403, "{'message':'no'}")).isCompletedExceptionally());
    }

    @Test
    void cancellingAFinishedCheckIsNotAnError() {
        assertTrue(cancel(new Reply(200, "{}")).join());
        assertFalse(cancel(new Reply(409, "{'message':'over'}")).join());
        assertTrue(cancel(new Reply(404, "{'message':'no'}")).isCompletedExceptionally());
    }

    @Test
    void theClientHasStartedOnceItIsConnected() {
        assertFalse(started("{'status':'created'}"));
        assertTrue(started("{'status':'connected','connectedAt':'2026-12-24T10:00:00Z'}"));
    }

    @Test
    void anAnswerWithoutAStateIsAnError() {
        assertTrue(api(new Reply(200, "{}")).checkStatus(new UUID(1, 2)).isCompletedExceptionally());
    }

    @Test
    void onlyAVersionIsShownAsAnUpdate() {
        assertEquals("1.2.3-beta+4", update("1.2.3-beta+4"));
        assertNull(update("1.2.3 visit site"));
        assertNull(update("1".repeat(33)));
    }

    private static String update(String version) {
        return api(new Reply(200, "{'supported':true,'update':'" + version + "'}"))
                .versionStatus(null)
                .join()
                .update();
    }

    @Test
    void whatTheProxyHasShownIsNotAskedForHere() {
        BackendApi api = api(new Reply(200, "{'shown':true}"));
        BasicPlayer moderator = new BasicPlayer(new UUID(1, 2), "Mod");
        assertTrue(api.loginCode(moderator).join().shown());
        assertTrue(api.addModerator(moderator).join().shown());
        assertTrue(api(new Reply(200, "{}")).loginCode(moderator).isCompletedExceptionally());
    }

    @Test
    void aRecentCheckIsTold() {
        Reply reply = new Reply(
                409,
                "{'code':'check_player_recent','message':'no','params':{'ago':9,'minutes':171,'page':'https://site/1'}}");
        CompletableFuture<?> started = api(reply).startCheck(new BasicPlayer(new UUID(1, 2), "Alex"), null);
        CompletionException error = assertThrows(CompletionException.class, started::join);
        RecentlyCheckedException recent = assertInstanceOf(RecentlyCheckedException.class, error.getCause());
        assertEquals("Alex", recent.nick());
        assertEquals(9, recent.minutesAgo());
        assertEquals(171, recent.minutesLeft());
        assertEquals("https://site/1", recent.earlierUrl());
    }

    @Test
    void anotherConflictIsAnOrdinaryRefusal() {
        Reply reply = new Reply(409, "{'code':'check_client_running','message':'no'}");
        CompletableFuture<?> started = api(reply).startCheck(new BasicPlayer(new UUID(1, 2), "Alex"), null);
        CompletionException error = assertThrows(CompletionException.class, started::join);
        assertInstanceOf(RefusedException.class, error.getCause());
    }

    @Test
    void againAndHoldAreSentOnlyWhenAsked() {
        List<String> bodies = new ArrayList<>();
        BackendApi api = new BackendApi(
                (asker, action, body) -> {
                    bodies.add(body);
                    return new CompletableFuture<>();
                },
                new EventBus());
        BasicPlayer player = new BasicPlayer(new UUID(1, 2), "Alex");
        api.startCheck(player, player);
        api.startCheck(player, player, true, true);
        api.releaseCheck(new UUID(3, 4), "released");
        assertFalse(bodies.get(0).contains("again"));
        assertFalse(bodies.get(0).contains("hold"));
        assertTrue(bodies.get(1).contains("\"again\":true,\"hold\":true"));
        assertEquals("{\"checkId\":\"" + new UUID(3, 4) + "\",\"reason\":\"released\"}", bodies.get(2));
    }

    private static BackendApi api(Reply reply) {
        return new BackendApi((asker, action, body) -> CompletableFuture.completedFuture(reply), new EventBus());
    }

    private static boolean started(String body) {
        return api(new Reply(200, body)).checkStatus(new UUID(3, 4)).join().clientStarted();
    }

    private static CompletableFuture<Boolean> cancel(Reply reply) {
        return api(reply).cancelCheck(new UUID(3, 4));
    }

    private static CompletableFuture<Boolean> remove(Reply reply) {
        return api(reply).removeModerator(new BasicPlayer(new UUID(1, 2), "Alex"));
    }

    @Test
    void onlyAFinalAnswerEndsTheRelease() {
        assertNull(releaseError(200, "{}"));
        assertNull(releaseError(404, "{'code':'check_not_found','message':'no'}"));
        assertInstanceOf(BackendApi.RefusedException.class, releaseError(400, "{'code':'bad_request','message':'no'}"));
        for (int status : new int[] {429, 500, 502, 503}) {
            assertInstanceOf(IllegalStateException.class, releaseError(status, "{'code':'busy','message':'later'}"));
        }
        assertFalse(releaseError(403, "<html>") instanceof BackendApi.RefusedException);
    }

    @Test
    void aBusySiteIsAskedForAModeratorAgain() {
        for (int status : new int[] {429, 500, 503}) {
            assertInstanceOf(IllegalStateException.class, attentionError(status));
        }
        assertInstanceOf(BackendApi.RefusedException.class, attentionError(409));
    }

    private static Throwable attentionError(int status) {
        return api(new Reply(status, "{'code':'busy','message':'later'}"))
                .askForModerator(new UUID(1, 2), "broke_off")
                .handle((done, error) -> error.getCause())
                .join();
    }

    private static Throwable releaseError(int status, String body) {
        BackendApi api = new BackendApi(
                (asker, action, request) -> CompletableFuture.completedFuture(new Reply(status, body)), new EventBus());
        return api.releaseCheck(new UUID(1, 2), "released")
                .handle((done, error) -> error == null ? null : error.getCause())
                .join();
    }
}
