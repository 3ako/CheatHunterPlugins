package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.event.EventBus;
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
import ch.zako.cheathunter.server.procedure.Procedure;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckToggleTest {
    private final FakeServer server = new FakeServer();
    private final FakePlayer moderator = new FakePlayer(1, "Mod", Procedure.PERMISSION);
    private final FakePlayer alex = new FakePlayer(2, "Alex");
    private final CompletableFuture<Reply> refused = new CompletableFuture<>();
    private final CompletableFuture<Reply> created = new CompletableFuture<>();
    private final List<CompletableFuture<Reply>> replies = new ArrayList<>(List.of(refused, created));
    private final List<String> requests = new ArrayList<>();
    private Procedure procedure;
    private CheckToggle toggle;

    @BeforeEach
    void start(@TempDir Path directory) throws Exception {
        server.online.addAll(List.of(moderator, alex));
        EventBus events = new EventBus();
        BackendApi api = new BackendApi(
                (asker, action, body) -> {
                    requests.add(action.wireName() + " " + body);
                    return action == Action.CREATE_CHECK
                            ? replies.remove(0)
                            : CompletableFuture.completedFuture(new Reply(200, "{}"));
                },
                events);
        Messages messages = Messages.load(directory, "en");
        ProcedureSettings settings = new ProcedureSettings(
                true,
                true,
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
        Replies answers = new Replies(server, messages, "c");
        toggle = new CheckToggle(server, api, messages, procedure, answers, "c");
        procedure.connect(new ApiBackend(api, answers));
        procedure.update(HoldUpdate.list(List.of()));
    }

    @Test
    void isBusyFromTheRequestToTheEndOfTheCheck() {
        assertFalse(toggle.busy());

        toggle.toggle(moderator, "Alex", "c");
        assertTrue(toggle.busy());
        assertTrue(requests.get(0).contains("\"hold\":true"), requests.get(0));
        refused.complete(new Reply(403, "{'code':'server_frozen','message':'no'}"));
        assertFalse(toggle.busy());

        toggle.toggle(moderator, "Alex", "c");
        created.complete(new Reply(200, "{'checkId':'00000000-0000-0000-0000-000000000009','code':'A','url':'u'}"));
        assertTrue(toggle.busy());
        toggle.toggle(moderator, "Alex", "c");
        assertFalse(toggle.busy());
    }

    @Test
    void whoIsExemptIsNotChecked() {
        alex.permissions().add("cheathunter.exempt");
        toggle.toggle(moderator, "Alex", "c");
        toggle.again("Alex", moderator);
        assertTrue(toggle.startAutomatic(alex, Release.AFTER_UPLOAD).isCompletedExceptionally());
        assertEquals(List.of(), requests);
        assertFalse(toggle.busy());
        assertEquals(2, moderator.received().size());
        for (Component answer : moderator.received()) {
            assertTrue(FakePlayer.plain(answer).contains("Alex has the permission cheathunter.exempt"));
        }
    }

    @Test
    void whoIsNotExemptIsCheckedAutomatically() {
        toggle.startAutomatic(alex, Release.AFTER_UPLOAD);
        assertEquals(1, requests.size());
    }

    @Test
    void aRunningCheckOfWhoBecomesExemptGoesOnUntilTheRelease() {
        replies.remove(refused);
        created.complete(new Reply(200, "{'checkId':'00000000-0000-0000-0000-000000000009','code':'A','url':'u'}"));
        toggle.toggle(moderator, "Alex", "c");
        alex.permissions().add("cheathunter.exempt");
        toggle.again("Alex", moderator);
        assertTrue(procedure.checks(alex.id()));
        toggle.toggle(moderator, "Alex", "c");
        assertFalse(procedure.checks(alex.id()));
    }

    @Test
    void onlyTheirModeratorStartsACheckAgain() {
        FakePlayer another = new FakePlayer(3, "Other", Procedure.PERMISSION);
        server.online.add(another);
        replies.remove(refused);
        created.complete(new Reply(200, "{'checkId':'00000000-0000-0000-0000-000000000009','code':'A','url':'u'}"));
        toggle.toggle(moderator, "Other", "c");
        requests.clear();

        toggle.again("Other", another);
        server.online.remove(moderator);
        toggle.again("Other", another);
        assertEquals(List.of(), requests);

        replies.add(created);
        toggle.again("Other", moderator);
        assertEquals(1, requests.size());
    }

    private static <T> T idle(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> null));
    }
}
