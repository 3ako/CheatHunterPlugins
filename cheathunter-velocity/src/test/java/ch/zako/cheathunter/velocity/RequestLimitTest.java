package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.core.backend.Action;
import org.junit.jupiter.api.Test;

class RequestLimitTest {
    @Test
    void everyServerHasItsOwnCountForAMinute() {
        RequestLimit limit = new RequestLimit();
        assertEquals(1, limit.count("a", Action.GET_CHECK, 7));
        assertEquals(2, limit.count("a", Action.CREATE_CHECK, 7));
        assertEquals(1, limit.count("b", Action.GET_CHECK, 7));
        assertEquals(1, limit.count("a", Action.GET_CHECK, 8));
    }

    @Test
    void aJoinDoesNotCount() {
        RequestLimit limit = new RequestLimit();
        limit.count("a", Action.HOLD_PLAYER, 7);
        limit.count("a", Action.REMOVE_MODERATOR, 7);
        assertEquals(1, limit.count("a", Action.GET_CHECK, 7));
    }
}
