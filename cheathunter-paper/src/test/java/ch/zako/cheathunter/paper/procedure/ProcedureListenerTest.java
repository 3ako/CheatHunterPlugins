package ch.zako.cheathunter.paper.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import org.junit.jupiter.api.Test;

class ProcedureListenerTest {
    @Test
    void onlyAClientThatIsGoneHasQuit() {
        assertTrue(ProcedureListener.quit(QuitReason.DISCONNECTED, null, false));
        assertTrue(ProcedureListener.quit(QuitReason.TIMED_OUT, null, false));
        assertTrue(ProcedureListener.quit(QuitReason.KICKED, "Timed out", false));
        assertFalse(ProcedureListener.quit(QuitReason.KICKED, "spam", false));
        assertTrue(ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null, true));
        assertFalse(ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null, false));
    }

    @Test
    void behindAProxyThisServerTellsWhyItEndedTheConnection() {
        assertEquals("spam", ProcedureListener.kickReason(QuitReason.KICKED, "spam", false, false));
        assertEquals("Timed out", ProcedureListener.kickReason(QuitReason.KICKED, "Timed out", false, false));
        assertEquals("Bad packet", ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, true, false));
        assertNull(ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, false, false), "the proxy crashed");
        assertNull(ProcedureListener.kickReason(QuitReason.DISCONNECTED, null, false, false), "maybe another server");
    }
}
