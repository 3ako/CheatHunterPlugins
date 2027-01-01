package ch.zako.cheathunter.server.procedure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommandNickTest {
    @ParameterizedTest
    @ValueSource(strings = {"Notch", "x_X_9", "Игрок", ".Bedrock", "*Bedrock", "a-b"})
    void ordinaryNickIsSafe(String nick) {
        assertTrue(CommandNick.safe(nick));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "@a", "*", "**", "-s", "Notch 1s", "a\nb", "\"a", "1.2.3.4", "<moderator>"})
    void nickThatChangesTheCommandIsNot(String nick) {
        assertFalse(CommandNick.safe(nick));
    }
}
