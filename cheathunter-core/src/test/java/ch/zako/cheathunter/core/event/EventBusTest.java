package ch.zako.cheathunter.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.event.CheckQuitEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventBusTest {
    @Test
    void aBrokenListenerStopsNobody() {
        EventBus events = new EventBus();
        List<String> heard = new ArrayList<>();
        events.subscribe(CheckQuitEvent.class, 1, event -> {
            throw new NoClassDefFoundError("gone");
        });
        events.subscribe(
                CheckQuitEvent.class, 0, event -> heard.add(event.player().nick()));
        events.fireQuit(new BasicPlayer(new UUID(0, 1), "Alex"));
        assertEquals(List.of("Alex"), heard);
        assertTrue(events.fireStart(new BasicPlayer(new UUID(0, 1), "Alex"), null));
    }
}
