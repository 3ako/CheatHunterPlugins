package ch.zako.cheathunter.paper.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import org.junit.jupiter.api.Test;

class ProcedureListenerTest {
    @Test
    void whateverEndsTheConnectionIsAQuitOrAKick() {
        assertTrue(ProcedureListener.quit(QuitReason.DISCONNECTED, null));
        assertTrue(ProcedureListener.quit(QuitReason.TIMED_OUT, null));
        assertTrue(ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null));
        assertTrue(ProcedureListener.quit(QuitReason.KICKED, "Timed out"));
        assertFalse(ProcedureListener.quit(QuitReason.KICKED, "spam"), "maybe a ban");
        assertEquals("spam", ProcedureListener.kickReason(QuitReason.KICKED, "spam", false));
        assertEquals("", ProcedureListener.kickReason(QuitReason.KICKED, null, false));
    }

    @Test
    void behindAProxyThisServerTellsWhyItEndedTheConnection() {
        assertEquals("Timed out", ProcedureListener.kickReason(QuitReason.KICKED, "Timed out", false));
        assertEquals("Timed out", ProcedureListener.kickReason(QuitReason.TIMED_OUT, null, false));
        assertEquals("Connection error", ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, true));
        assertNull(ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, false), "maybe another server");
        assertNull(ProcedureListener.kickReason(QuitReason.DISCONNECTED, null, false), "maybe another server");
    }
}
