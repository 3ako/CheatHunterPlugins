package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.RecentlyCheckedException;
import ch.zako.cheathunter.core.backend.BackendApi.RefusedException;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.FakeServer;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepliesTest {
    @TempDir
    Path directory;

    private String tagged;

    @Test
    void aRefusalTellsWhoLacksWhat() throws Exception {
        String notLinked = refusal("server_member_not_found");
        assertTrue(notLinked.contains("/ch link"), notLinked);
        assertEquals(notLinked, refusal("server_member_not_linked"));
        assertTrue(refusal("server_role_forbidden").contains("config.yml"));
        assertTrue(refusal("server_frozen").endsWith("Refused: the reason"));
        assertTrue(refusal(null).endsWith("Refused: the reason"));
    }

    @Test
    void aRecentCheckIsAWarningWithTwoButtons() throws Exception {
        String text = answer(new RecentlyCheckedException("Alex", 9, 171, "https://site/1"));
        assertTrue(text.contains("Alex was already checked 9 min ago"), text);
        assertTrue(text.contains("possible in 2 h 51 min"), text);
        assertFalse(text.contains("Refused"), text);
        assertTrue(tagged.contains("<click:open_url:'https://site/1'>"), tagged);
        assertTrue(tagged.contains("<click:suggest_command:'/ch again Alex'>"), tagged);
    }

    private String refusal(String code) throws Exception {
        return answer(new RefusedException(code, "the reason"));
    }

    private String answer(RuntimeException cause) throws Exception {
        FakePlayer moderator = new FakePlayer(1, "Mod");
        Replies replies = new Replies(new FakeServer(), Messages.load(directory, "en"), "ch");
        CompletionException error = new CompletionException(cause);
        replies.answer(moderator, CompletableFuture.failedFuture(error), result -> {});
        MiniMessage text = MiniMessage.miniMessage();
        tagged = text.serialize(moderator.received().get(0));
        return text.stripTags(tagged);
    }
}
