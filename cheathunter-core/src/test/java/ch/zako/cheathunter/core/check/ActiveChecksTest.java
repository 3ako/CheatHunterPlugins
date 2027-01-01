package ch.zako.cheathunter.core.check;

import static ch.zako.cheathunter.core.check.Fixture.FIRST;
import static ch.zako.cheathunter.core.check.Fixture.SECOND;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActiveChecksTest {
    private final Fixture f = new Fixture();
    private final Fixture.Player steve = new Fixture.Player("Steve");

    @Test
    void aWatchedPlayerIsReportedWhicheverComesFirst() {
        f.checks.watch(FIRST, "sTEVE", "salt");
        assertEquals(List.of(), f.events());
        f.checks.online(steve);
        f.checks.watch(SECOND, "steve", "other");

        assertEquals(List.of("player.online 1", "player.online 2"), f.events());
        var first = JsonParser.parseString(f.sent.get(0)).getAsJsonObject();
        assertEquals("lobby", first.get("server").getAsString());
        assertEquals(
                IpHash.of("salt", new InetSocketAddress("1.2.3.4", 1)),
                first.get("ipHash").getAsString());
    }

    @Test
    void aWatchWithoutSaltIsRejectedAndDoesNotBreakOtherChecks() {
        assertThrows(IllegalArgumentException.class, () -> f.checks.watch(FIRST, "steve", null));
        assertThrows(IllegalArgumentException.class, () -> f.checks.watch(FIRST, "steve", " "));
        f.checks.watch(SECOND, "steve", "salt");
        f.checks.online(steve);
        assertEquals(List.of("player.online 2"), f.events());
    }

    @Test
    void anEndedCheckHearsNothingMore() {
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.unwatch(FIRST);
        f.checks.unwatch(SECOND);
        f.checks.online(steve);
        f.checks.offline(steve);
        f.checks.burst(FIRST, "1", 100, 1);

        assertEquals(List.of(), f.events());
        assertEquals(List.of(), f.scheduled);
    }

    @Test
    void aLateQuitOfAnOldConnectionIsIgnored() {
        var again = new Fixture.Player("Steve");
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.online(steve);
        f.checks.online(again);
        f.sent.clear();

        f.checks.offline(steve);
        assertEquals(List.of(), f.events());
        f.checks.offline(again);
        f.checks.offline(again);
        assertEquals(List.of("player.offline 1"), f.events());
    }

    @Test
    void aBurstFollowsItsSlots() {
        f.checks.online(steve);
        f.checks.watch(FIRST, "Steve", "salt");
        f.sent.clear();

        f.checks.burst(FIRST, "101", 250, 10_000);
        assertEquals(List.of(steve), f.started);
        var burst = f.scheduled.get(0);
        assertEquals(250, burst.periodMillis());
        burst.tick(4);

        assertEquals(List.of(4096, 4096, 1808, 4096, 4096, 1808), steve.junk);
        assertEquals(List.of("burst.started 1", "burst.finished 1"), f.events());
        burst.tick(1);
        assertTrue(burst.future().isCancelled());
        assertEquals(2, f.sent.size());
    }

    @Test
    void aQuitOrTheEndOfTheCheckStopsItsBurstOnly() {
        var alex = new Fixture.Player("Alex");
        f.checks.online(steve);
        f.checks.online(alex);
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.watch(SECOND, "Alex", "salt");
        f.checks.burst(FIRST, "11", 100, 1);
        f.checks.burst(SECOND, "11", 100, 1);
        f.scheduled.forEach(burst -> burst.tick(1));
        f.sent.clear();

        f.checks.offline(steve);
        f.scheduled.forEach(burst -> burst.tick(2));

        assertEquals(List.of("player.offline 1", "burst.finished 2"), f.events());
        assertEquals(1, steve.junk.size());
        assertEquals(2, alex.junk.size());

        f.checks.burst(SECOND, "11", 100, 1);
        f.checks.unwatch(SECOND);
        f.scheduled.get(2).tick(1);
        assertEquals(2, alex.junk.size());
        assertTrue(f.scheduled.get(2).future().isCancelled());
    }

    @Test
    void aNewBurstReplacesTheRunningOne() {
        f.checks.online(steve);
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.burst(FIRST, "11", 100, 1);
        f.checks.burst(FIRST, "1", 100, 2);

        f.scheduled.get(0).tick(1);
        f.scheduled.get(1).tick(1);

        assertEquals(List.of(2), steve.junk);
        assertTrue(f.scheduled.get(0).future().isCancelled());
    }

    @Test
    void onePlayerGetsOneBurstAtATime() {
        f.checks.online(steve);
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.watch(SECOND, "Steve", "salt");
        f.checks.burst(FIRST, "1", 100, 1);
        f.checks.burst(SECOND, "1", 100, 2);

        assertTrue(f.scheduled.get(0).future().isCancelled());
        assertEquals(
                List.of(0L, 100L),
                List.of(f.scheduled.get(0).delayMillis(), f.scheduled.get(1).delayMillis()));
        f.scheduled.forEach(burst -> burst.tick(1));
        assertEquals(List.of(2), steve.junk);
    }

    @Test
    void aSimilarNickDoesNotTakeOverACheck() {
        var similar = new Fixture.Player("sTEVE");
        f.checks.online(similar);
        f.checks.online(steve);
        f.checks.watch(FIRST, "Steve", "salt");
        f.sent.clear();

        f.checks.offline(similar);
        f.checks.online(similar);
        assertEquals(List.of(), f.events());
        f.checks.burst(FIRST, "1", 100, 1);
        assertEquals(List.of(steve), f.started);
        f.checks.offline(steve);
        f.checks.online(similar);
        f.checks.online(steve);
        assertEquals(List.of("player.offline 1", "player.online 1"), f.events());
    }

    @Test
    void aWatchOutOfLimitsIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> f.checks.watch(FIRST, "s".repeat(65), "salt"));
        assertThrows(IllegalArgumentException.class, () -> f.checks.watch(FIRST, "steve", "s".repeat(257)));
        for (int i = 0; i < 1000; i++) {
            f.checks.watch(new UUID(1, i), "alex", "salt");
        }
        assertThrows(IllegalStateException.class, () -> f.checks.watch(FIRST, "steve", "salt"));
        assertDoesNotThrow(() -> f.checks.watch(new UUID(1, 0), "steve", "salt"));
    }

    @Test
    void noBurstForAnAbsentPlayer() {
        f.checks.watch(FIRST, "Steve", "salt");
        f.checks.burst(FIRST, "1", 100, 1);

        assertEquals(List.of(), f.scheduled);
        assertEquals(List.of(), f.started);
    }

    @Test
    void aBurstOutOfLimitsIsRefused() {
        f.checks.online(steve);
        f.checks.watch(FIRST, "Steve", "salt");

        assertDoesNotThrow(() -> f.checks.burst(FIRST, "1".repeat(120), 100, 64 * 1024));
        assertDoesNotThrow(() -> f.checks.burst(FIRST, "0", 5000, 1));
        refused("", 100, 1);
        refused("1".repeat(121), 100, 1);
        refused("1x", 100, 1);
        refused("1", 99, 1);
        refused("1", 5001, 1);
        refused("1", 100, 0);
        refused("1", 100, 64 * 1024 + 1);
        assertEquals(2, f.scheduled.size());
    }

    private void refused(String slots, int slotMs, int slotBytes) {
        assertThrows(IllegalArgumentException.class, () -> f.checks.burst(FIRST, slots, slotMs, slotBytes));
    }
}
