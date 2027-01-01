package ch.zako.cheathunter.server.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArrivalTimesTest {
    private static final UUID CHECK = new UUID(0, 1);
    private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-12-25T10:00:00Z");

    private final ArrivalTimes times = new ArrivalTimes();

    @Test
    void theTimeGoesOnFromTheStartOfTheCheck() {
        assertEquals(320, left(100, 420));
        assertEquals(20, left(400, 420));
    }

    @Test
    void theLeastTimeIsGivenOnce() {
        assertEquals(120, left(400, 420));
        assertEquals(20, left(500, 420));
        assertEquals(1, left(1000, 420));
    }

    @Test
    void theLimitIsNeverExceeded() {
        assertEquals(420, left(-3600, 420), "the clock of the server is behind");
        assertEquals(60, new ArrivalTimes().secondsLeft(CHECK, CREATED, 60, 120, CREATED.plusHours(1)));
        assertEquals(0, left(0, 0), "no limit");
    }

    private int left(int age, int limit) {
        return times.secondsLeft(CHECK, CREATED, limit, 120, CREATED.plusSeconds(age));
    }
}
