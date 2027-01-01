package ch.zako.cheathunter.server.procedure;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

// a change of the server does not start the timer anew, only the first one gives the least time
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ArrivalTimes {
    // by check
    Map<UUID, OffsetDateTime> ends = new HashMap<>();

    int secondsLeft(UUID check, OffsetDateTime createdAt, int limit, int least, OffsetDateTime now) {
        if (limit <= 0) {
            return 0;
        }
        ends.values().removeIf(end -> end.isBefore(now.minusDays(1)));
        OffsetDateTime end = ends.computeIfAbsent(check, id -> {
            OffsetDateTime first = now.plusSeconds(Math.min(least, limit));
            OffsetDateTime full = createdAt.plusSeconds(limit);
            return full.isBefore(first) ? first : full;
        });
        return (int) Math.max(1, Math.min(limit, Duration.between(now, end).toSeconds()));
    }
}
