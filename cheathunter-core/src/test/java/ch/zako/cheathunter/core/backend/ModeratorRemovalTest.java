package ch.zako.cheathunter.core.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

class ModeratorRemovalTest {
    private static final UUID MODERATOR = new UUID(1, 2);
    private static final UUID PLAYER = new UUID(3, 4);

    private final List<String> sent = new ArrayList<>();
    private Reply watched = new Reply(200, "{\"ids\":[\"" + MODERATOR + "\"]}");

    private final ModeratorRemoval removal = new ModeratorRemoval(
            (action, language, body) -> {
                sent.add(action.wireName() + " " + body);
                return CompletableFuture.completedFuture(
                        action == Action.WATCH_MODERATORS ? watched : new Reply(200, "{}"));
            },
            NOPLogger.NOP_LOGGER);

    @Test
    void onlyAModeratorIsRemovedAndOnce() {
        assertEquals(204, remove(MODERATOR), "nothing is known yet");
        removal.refresh();
        assertEquals(204, remove(PLAYER));
        assertEquals(200, remove(MODERATOR));
        assertEquals(204, remove(MODERATOR));
        assertEquals(List.of("moderator.watch {}", "moderator.remove {\"id\":\"" + MODERATOR + "\"}"), sent);
    }

    @Test
    void nobodyIsRemovedAfterTheKeyLosesTheRight() {
        removal.refresh();
        watched = new Reply(403, "{}");
        removal.refresh();
        assertEquals(204, remove(MODERATOR));
    }

    @Test
    void aRestartOfTheBackendKeepsTheList() {
        removal.refresh();
        watched = new Reply(502, "<html>");
        removal.refresh();
        assertEquals(200, remove(MODERATOR));
    }

    private int remove(UUID id) {
        return removal.remove(id, "en").join().status();
    }
}
