package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.hold.HeldCheck;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

// who has quit the network, until the server that held them has punished and released them. Only under the lock of
// HoldRelay
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class NetworkQuits {
    private static final long QUIT_NANOS = TimeUnit.SECONDS.toNanos(30);

    // by player
    Map<UUID, Quit> quits = new HashMap<>();

    void add(UUID player, String nick, String server) {
        quits.put(player, new Quit(nick, server, System.nanoTime()));
    }

    // false: the player has not quit
    boolean remove(UUID player) {
        return quits.remove(player) != null;
    }

    void released(HeldCheck check) {
        quits.entrySet()
                .removeIf(quit -> check.of(quit.getKey(), quit.getValue().nick()));
    }

    List<UUID> from(String server) {
        return quits.entrySet().stream()
                .filter(quit -> quit.getValue().server().equals(server))
                .map(Map.Entry::getKey)
                .toList();
    }

    // held: by player and nick. A new check comes to the list a little later than the player gets it
    void forgetOld(BiPredicate<UUID, String> held) {
        long now = System.nanoTime();
        quits.entrySet()
                .removeIf(quit -> now - quit.getValue().at() > QUIT_NANOS
                        && !held.test(quit.getKey(), quit.getValue().nick()));
    }

    private record Quit(String nick, String server, long at) {}
}
