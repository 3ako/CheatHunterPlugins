package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.queue.QueueUpdate;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

// shows the queue to the servers that hold players. Only under the lock of HoldRelay
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QueueRelay {
    GameServers servers;

    // null: a backend without the queue
    @NonFinal
    QueueUpdate queue;

    boolean available() {
        return queue != null;
    }

    // false: the same as before
    boolean update(QueueUpdate next) {
        boolean changed = !next.equals(queue);
        queue = next;
        return changed;
    }

    void clear() {
        queue = null;
    }

    // released: the queue may still name them
    void show(Collection<String> holders, Set<UUID> released) {
        if (queue == null) {
            return;
        }
        QueueUpdate shown = new QueueUpdate(queue.queue().stream()
                .filter(waiting -> !released.contains(waiting.checkId()))
                .toList());
        holders.forEach(server -> servers.send(server, shown));
    }
}
