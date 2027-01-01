package ch.zako.cheathunter.core.hold;

import jakarta.annotation.Nullable;
import java.util.List;
import java.util.UUID;

// player null: about everybody. UP with a player but without checks: the player is on another server now
// left: the player has quit the network
// arrived: from another server, what this one remembers of the player is old
public record HoldUpdate(
        Link link, @Nullable UUID player, @Nullable List<HeldCheck> checks, boolean arrived, boolean left) {
    public HoldUpdate(Link link, @Nullable UUID player, @Nullable List<HeldCheck> checks, boolean arrived) {
        this(link, player, checks, arrived, false);
    }

    public static HoldUpdate list(List<HeldCheck> checks) {
        return new HoldUpdate(Link.UP, null, checks, false);
    }

    public static HoldUpdate link(Link link) {
        return new HoldUpdate(link, null, null, false);
    }

    public static HoldUpdate moved(UUID player) {
        return new HoldUpdate(Link.UP, player, null, false);
    }

    public static HoldUpdate quit(UUID player) {
        return new HoldUpdate(Link.UP, player, null, false, true);
    }

    public static HoldUpdate refused(UUID player) {
        return new HoldUpdate(Link.REFUSED, player, null, false);
    }

    // a proxy without the plugin lets clients write here: they may tell of themselves only.
    // A lost link and a move to another server free nobody who is here
    public boolean allowedThrough(UUID carrier) {
        return link != null && carrier.equals(player) || checks == null && (link == Link.DOWN || link == Link.UP);
    }

    public enum Link {
        UP,
        DOWN,
        REFUSED
    }
}
