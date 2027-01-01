package ch.zako.cheathunter.server.procedure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RelocationTest {
    @Test
    void aTeleportElsewhereLeaves() {
        assertTrue(Relocation.leaves("COMMAND", true, 50));
        assertTrue(Relocation.leaves("ENDER_PEARL", true, 2));
        assertTrue(Relocation.leaves("PLUGIN", false, 0));
        assertTrue(Relocation.leaves("UNKNOWN", false, 0));
    }

    @Test
    void theServerPuttingThePlayerInPlaceDoesNot() {
        assertFalse(Relocation.leaves("UNKNOWN", true, 0));
        assertFalse(Relocation.leaves("DISMOUNT", true, 1.5));
        assertFalse(Relocation.leaves("EXIT_BED", true, 1.5));
        assertFalse(Relocation.leaves("PLUGIN", true, 0));
    }
}
