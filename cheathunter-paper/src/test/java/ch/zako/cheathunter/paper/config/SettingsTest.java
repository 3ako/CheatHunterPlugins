package ch.zako.cheathunter.server.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettingsTest {
    @TempDir
    Path directory;

    @Test
    void apiOnlyIsOffUntilTurnedOn() throws IOException {
        assertFalse(Settings.load(directory).apiOnly());
        assertTrue(load("api-only: true").apiOnly());
    }

    @Test
    void aTimeoutIsPunishedByDefaultAndAnEmptyListTurnsItOff() throws IOException {
        assertEquals(
                List.of("tempban <player> 30d Отказ от проверки (<check>)"),
                Settings.load(directory).procedure().timeoutCommands());
        assertTrue(load("procedure: {timeout-commands: []}")
                .procedure()
                .timeoutCommands()
                .isEmpty());
        assertEquals(
                List.of("ban <player>"),
                load("procedure: {timeout-commands: ['ban <player>']}")
                        .procedure()
                        .timeoutCommands());
    }

    @Test
    void behindAHiddenProxyAQuitIsPunishedOnlyWhenTurnedOn() throws IOException {
        String command = "ipban <player> --sender=&cCheatHunter 30d 1.1 (Выход из игры) mod <moderator>";
        String commands = "quit-commands: ['" + command + "']";
        ProcedureSettings off = load("procedure: {" + commands + "}").procedure();
        assertEquals(List.of(), off.behindProxy(true).quitCommands());
        assertEquals(List.of(command), off.behindProxy(false).quitCommands());

        ProcedureSettings on = load("procedure: {" + commands + ", quit-commands-behind-proxy: true}")
                .procedure();
        assertEquals(List.of(command), on.behindProxy(true).quitCommands());
        assertTrue(on.behindProxy(true).quitCommandsBehindProxy());
        assertFalse(on.behindProxy(false).quitCommandsBehindProxy());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "api-only: ture",
                "procedure: off",
                "outbound-proxy: []",
                "outbound-proxy: {type: [socks5], host: [a]}"
            })
    void aMistakeDoesNotTurnIntoADefault(String text) {
        assertThrows(IOException.class, () -> load(text));
    }

    private Settings load(String text) throws IOException {
        Files.writeString(directory.resolve("config.yml"), text);
        return Settings.load(directory);
    }
}
