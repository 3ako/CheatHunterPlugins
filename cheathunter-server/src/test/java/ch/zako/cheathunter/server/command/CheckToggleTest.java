package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckToggleTest {
    @Test
    void isBusyFromTheRequestToTheEndOfTheCheck(@TempDir Path directory) throws Exception {
        FakeServer server = new FakeServer();
        FakePlayer moderator = new FakePlayer(1, "Mod", Procedure.PERMISSION);
        server.online.addAll(List.of(moderator, new FakePlayer(2, "Alex")));
        CompletableFuture<Reply> refused = new CompletableFuture<>();
        CompletableFuture<Reply> created = new CompletableFuture<>();
        List<CompletableFuture<Reply>> replies = new ArrayList<>(List.of(refused, created));
        List<String> requests = new ArrayList<>();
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
        Procedure procedure = new Procedure(
                server,
                settings,
                List.of("c"),
                messages,
                events,
                log,
                idle(CheckWindow.class),
                idle(HoldingPlace.class));
        Replies answers = new Replies(server, messages, "c");
        CheckToggle toggle = new CheckToggle(server, api, messages, procedure, answers, "c");
        procedure.connect(new ApiBackend(api, answers));
        procedure.update(HoldUpdate.list(List.of()));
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

    private static <T> T idle(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> null));
    }
}
