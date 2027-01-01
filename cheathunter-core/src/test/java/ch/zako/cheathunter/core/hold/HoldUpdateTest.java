package ch.zako.cheathunter.core.hold;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.core.hold.HoldUpdate.Link;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HoldUpdateTest {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final UUID OTHER = new UUID(0, 2);

    @Test
    void aPlayerCarriesOnlyTheirOwnChecksAndRefusal() {
        for (Link link : Link.values()) {
            allowed(true, new HoldUpdate(link, PLAYER, List.of(), false));
            allowed(false, new HoldUpdate(link, OTHER, List.of(), false));
            allowed(false, new HoldUpdate(link, null, List.of(), false));
        }
        allowed(true, new HoldUpdate(Link.REFUSED, PLAYER, null, false));
        allowed(false, new HoldUpdate(Link.REFUSED, OTHER, null, false));
        allowed(false, HoldUpdate.link(Link.REFUSED));
    }

    @Test
    void anyPlayerCarriesALostLinkAndAMove() {
        allowed(true, HoldUpdate.link(Link.DOWN));
        allowed(true, new HoldUpdate(Link.UP, OTHER, null, false));
        allowed(false, new HoldUpdate(null, OTHER, null, false));
        allowed(false, new HoldUpdate(null, PLAYER, List.of(), false));
    }

    private static void allowed(boolean allowed, HoldUpdate update) {
        assertEquals(allowed, update.allowedThrough(PLAYER), update.toString());
    }
}
