package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.server.config.CheckLogSettings;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.log.CheckRecord;
import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.FakeServer;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogCommandTest {
    private final FakePlayer moderator = new FakePlayer(1, "Mod");

    @Test
    void theChecksAreShownWithTheResultInWords(@TempDir Path directory) throws IOException {
        CheckLog log = log(CheckLogSettings.Type.FILE, directory);
        LocalDateTime time = LocalDateTime.of(2026, 1, 2, 3, 4);
        log.add(new CheckRecord(
                time, time, "Alex", new UUID(0, 1), "Mod", new UUID(0, 2), true, "timed_out", "https://page"));
        run(log, directory, "Nobody");
        run(log, directory, "alex");

        List<String> texts =
                moderator.received().stream().map(FakePlayer::plain).toList();
        assertEquals(3, texts.size());
        assertTrue(texts.get(0).contains("no checks"), texts.get(0));
        assertEquals("02.01.2026 03:04 Alex, checked by Mod on lobby: time is up", texts.get(2));
    }

    @Test
    void aLogThatIsOffSaysSo(@TempDir Path directory) throws IOException {
        run(log(CheckLogSettings.Type.NONE, directory), directory, "Alex");
        assertTrue(FakePlayer.plain(moderator.received().get(0)).contains("turned off"));
    }

    private void run(CheckLog log, Path directory, String nick) throws IOException {
        new LogCommand(new FakeServer(), Messages.load(directory, "en"), log).execute(moderator, List.of(nick));
    }

    private static CheckLog log(CheckLogSettings.Type type, Path directory) {
        return new CheckLog(
                new CheckLogSettings(type, "lobby", null), directory, new FakeServer().logger(), Runnable::run);
    }
}
