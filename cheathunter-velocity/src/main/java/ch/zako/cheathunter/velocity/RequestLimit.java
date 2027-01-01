package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.backend.Action;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

// all servers share the key: one of them must not use up its requests
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class RequestLimit {
    static final int PER_MINUTE = 300;
    // asked on every join, the proxy answers them itself
    private static final Set<Action> FREE =
            EnumSet.of(Action.HOLD_PLAYER, Action.CONNECT_PLAYER, Action.REMOVE_MODERATOR);

    // by server
    Map<String, Window> windows = new ConcurrentHashMap<>();

    int count(String server, Action action) {
        return count(server, action, TimeUnit.NANOSECONDS.toMinutes(System.nanoTime()));
    }

    // in this minute, with this request
    int count(String server, Action action, long minute) {
        if (FREE.contains(action)) {
            return 0;
        }
        return windows.merge(
                        server,
                        new Window(minute, 1),
                        (old, first) -> old.minute() == minute ? new Window(minute, old.count() + 1) : first)
                .count();
    }

    private record Window(long minute, int count) {}
}
