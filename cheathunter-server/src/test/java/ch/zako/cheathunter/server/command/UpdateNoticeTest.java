package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.UpdateWatch;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.FakeServer;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpdateNoticeTest {
    private final FakeServer server = new FakeServer();
    private final FakePlayer admin = new FakePlayer(1, "Admin");
    private final List<String> asked = new ArrayList<>();
    private Reply reply = new Reply(200, "{\"supported\":true,\"update\":\"9.0.0\"}");
    private UpdateWatch updates;
    private UpdateNotice notice;

    @BeforeEach
    void create(@TempDir Path directory) throws IOException {
        BackendApi api = new BackendApi(
                (asker, action, body) -> {
                    asked.add(action.wireName());
                    return CompletableFuture.completedFuture(reply);
                },
                new EventBus());
        updates = new UpdateWatch(api, server.logger());
        notice = new UpdateNotice(server, updates, Messages.load(directory, "en"));
        admin.permissions().add(UpdateNotice.PERMISSION);
        server.online.add(admin);
    }

    @Test
    void anAdminIsToldAboutAnUpdate() {
        updates.refresh();
        join(admin);
        assertEquals(1, admin.received().size());
        assertTrue(FakePlayer.plain(admin.received().get(0)).contains("9.0.0"));
        assertEquals(List.of("plugin.version"), asked, "the last answer is enough");
    }

    @Test
    void othersAreNotTold() {
        FakePlayer player = new FakePlayer(2, "Alex");
        server.online.add(player);
        join(player);
        assertEquals(List.of(), player.received());
        assertEquals(List.of(), asked);
    }

    @Test
    void anUnsupportedVersionIsToldWithTheUpdate() {
        reply = new Reply(200, "{\"supported\":false,\"update\":\"9.0.0\"}");
        join(admin);
        assertEquals(2, admin.received().size());
    }

    @Test
    void theLatestVersionAndAnOldBackendAreSilent() {
        reply = new Reply(404, "{\"code\":\"api_action_unknown\",\"message\":\"no\"}");
        join(admin);
        reply = new Reply(200, "{\"supported\":true}");
        join(admin);
        assertEquals(List.of(), admin.received());
    }

    private void join(FakePlayer player) {
        notice.joined(player.id());
        server.pass(UpdateNotice.JOIN_DELAY_SECONDS);
    }
}
