package ch.zako.cheathunter.server.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CountdownTest {
    @Test
    void expiresOnceAndRunsAgainAfterMoreTime() {
        Countdown countdown = new Countdown(2);
        assertFalse(countdown.tick());
        assertTrue(countdown.tick());
        assertFalse(countdown.tick());
        countdown.add(1);
        assertTrue(countdown.tick());
    }

    @Test
    void standsStillWhilePaused() {
        Countdown countdown = new Countdown(5);
        countdown.togglePause();
        countdown.tick();
        assertEquals(5, countdown.left());
        countdown.togglePause();
        countdown.tick();
        assertEquals(4, countdown.left());
    }

    @Test
    void takingTooMuchTimeAwayLetsItRunOut() {
        Countdown countdown = new Countdown(60);
        countdown.add(120);
        assertEquals(180, countdown.total());
        countdown.add(-600);
        assertEquals(1, countdown.left());
        assertEquals(180, countdown.total());
        assertTrue(countdown.tick());
        countdown.add(-60);
        assertEquals(0, countdown.left());
    }
}
