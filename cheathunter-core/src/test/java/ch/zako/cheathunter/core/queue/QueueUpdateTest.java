package ch.zako.cheathunter.core.queue;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.Gson;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class QueueUpdateTest {
    @Test
    void aQueueOutOfLimitsIsRefused() {
        assertDoesNotThrow(() -> queue(45, "").validate());
        assertThrows(IllegalArgumentException.class, () -> queue(46, "").validate());
        assertThrows(NullPointerException.class, () -> queue(1, ",'claim':{}").validate());
    }

    private static QueueUpdate queue(int size, String more) {
        String waiting = "{'checkId':'00000000-0000-0000-0000-000000000001','playerNick':'Alex','url':'url',"
                + "'reason':'broke_off','since':'2026-12-25T10:00:00Z'" + more + "}";
        return new Gson()
                .fromJson(
                        "{'queue':[" + String.join(",", Collections.nCopies(size, waiting)) + "]}", QueueUpdate.class);
    }
}
