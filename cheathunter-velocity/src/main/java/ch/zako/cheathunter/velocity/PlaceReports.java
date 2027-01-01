package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.hold.HeldCheck;
import jakarta.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

// tells the backend on which server the player of a check is. Only under the lock of HoldRelay
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class PlaceReports {
    // by check and server, null: not in the game
    BiFunction<UUID, String, CompletableFuture<Void>> backend;
    ReentrantLock lock;

    // by check: the last place told to the backend, empty: not in the game
    Map<UUID, String> places = new HashMap<>();
    // of them: the backend has not answered yet
    Set<UUID> telling = new HashSet<>();

    void tell(List<HeldCheck> checks, @Nullable String server) {
        String now = Objects.requireNonNullElse(server, "");
        for (HeldCheck check : checks) {
            UUID id = check.checkId();
            String known = places.getOrDefault(id, Objects.requireNonNullElse(check.server(), ""));
            if (now.equals(known)) {
                continue;
            }
            places.put(id, now);
            telling.add(id);
            backend.apply(id, server).whenComplete((done, error) -> told(id, now, error == null));
        }
    }

    private void told(UUID check, String server, boolean known) {
        lock.lock();
        try {
            telling.remove(check);
            if (!known) {
                places.remove(check, server);
            }
        } finally {
            lock.unlock();
        }
    }

    // a new list knows better: another proxy may have told an older place
    void listed(Collection<UUID> checks) {
        places.keySet().retainAll(checks);
        places.keySet().retainAll(telling);
    }

    void clear() {
        places.clear();
    }
}
