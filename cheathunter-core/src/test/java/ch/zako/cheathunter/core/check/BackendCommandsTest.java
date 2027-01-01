package ch.zako.cheathunter.core.check;

import static ch.zako.cheathunter.core.check.Fixture.FIRST;
import static ch.zako.cheathunter.core.check.Fixture.SECOND;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

class BackendCommandsTest {
    private final Fixture f = new Fixture();
    private final List<HoldUpdate> updates = new ArrayList<>();
    private final List<QueueUpdate> queues = new ArrayList<>();
    private final BackendCommands commands =
            new BackendCommands(f.checks, updates::add, queues::add, NOPLogger.NOP_LOGGER);

    @Test
    void theCommandsOfTheBackendDriveACheck() {
        f.checks.online(new Fixture.Player("Steve"));
        handle("{'type':'watch','checkId':'" + FIRST + "','player':'Steve','salt':'s','added':1}");
        handle("{'type':'burst','checkId':'" + FIRST + "','slots':'1','slotMs':200,'slotBytes':8}");
        f.scheduled.get(0).tick(2);
        handle("{'type':'unwatch','checkId':'" + FIRST + "'}");
        handle("{'type':'burst','checkId':'" + FIRST + "','slots':'1','slotMs':200,'slotBytes':8}");

        assertEquals(List.of("player.online 1", "burst.started 1", "burst.finished 1"), f.events());
        assertEquals(1, f.scheduled.size());
    }

    @Test
    void theListOfHeldChecksIsReadWhole() {
        handle("{'type':'checks','checks':[]}");
        handle("{'type':'checks','checks':[{'checkId':'" + FIRST + "','playerNick':'Steve','url':'u',"
                + "'createdAt':'2026-12-25T10:00:00Z','code':'A','client':'lost','moderatorId':'mod-17'},"
                + "{'checkId':'" + SECOND + "','playerNick':'Alex','url':'u','playerUuid':'" + FIRST + "',"
                + "'createdAt':'2026-12-25T10:00:00+03:00','client':'later version'}]}");

        assertEquals(List.of(), updates.get(0).checks());
        List<HeldCheck> checks = updates.get(1).checks();
        assertEquals(HeldCheck.Client.LOST, checks.get(0).client());
        assertEquals("mod-17", checks.get(0).moderatorId());
        assertTrue(checks.get(0).of(SECOND, "sTEVE"));
        assertNull(checks.get(1).client());
        assertFalse(checks.get(1).of(SECOND, "Alex"));
    }

    @Test
    void theQueueHasWhoWaitsForAModeratorTheLongestFirst() {
        handle("{'type':'checks','checks':[]}");
        assertEquals(List.of(), queues);

        String check = "{'checkId':'%s','playerNick':'%s','url':'u','createdAt':'2026-12-25T10:00:00Z','code':'A'%s}";
        handle("{'type':'checks','queue':true,'checks':["
                + check.formatted(FIRST, "Steve", ",'attention':{'reason':'broke_off','at':'2026-12-25T10:05:00Z'}")
                + ","
                + check.formatted(new UUID(0, 7), "Nobody", "") + ","
                + check.formatted(
                        SECOND,
                        "Alex",
                        ",'server':'a','attention':{'reason':'timed_out','at':'2026-12-25T10:04:00Z'},"
                                + "'claim':{'moderatorId':'" + FIRST + "','moderatorName':'Mod','at':'x'}")
                + "]}");
        List<QueueUpdate.Waiting> queue = queues.get(0).queue();
        assertEquals(
                List.of("Alex", "Steve"),
                queue.stream().map(QueueUpdate.Waiting::playerNick).toList());
        assertEquals("a", queue.get(0).server());
        assertTrue(queue.get(0).claim().by(FIRST));
        assertNull(queue.get(1).claim());
    }

    @Test
    void aBadMessageIsDroppedAndDoesNotThrow() {
        for (String text : List.of(
                "",
                "null",
                "[]",
                "not json",
                "{}",
                "{'type':null}",
                "{'type':'reboot'}",
                "{'type':'watch','checkId':'x','player':'Steve','salt':'s'}",
                "{'type':'watch','checkId':'" + FIRST + "','salt':'s'}",
                "{'type':'watch','player':'Steve','salt':'s'}",
                "{'type':'unwatch'}",
                "{'type':'checks'}",
                "{'type':'checks','checks':[{'playerNick':'Steve'}]}",
                "{'type':'burst','checkId':'" + FIRST + "'}")) {
            assertDoesNotThrow(() -> handle(text), text);
        }
        f.checks.online(new Fixture.Player("Steve"));

        assertEquals(List.of(), f.events());
        assertEquals(List.of(), updates);
        assertEquals(List.of(), f.scheduled);
    }

    private void handle(String text) {
        commands.handle(text.replace('\'', '"'));
    }
}
