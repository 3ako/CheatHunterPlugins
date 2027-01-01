package ch.zako.cheathunter.core.queue;

import ch.zako.cheathunter.core.hold.HeldCheck;
import jakarta.annotation.Nullable;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

// players who wait for a moderator on the whole network, the longest wait first. Only to show
public record QueueUpdate(List<Waiting> queue) {
    // the rows of a chest without the last one
    public static final int LIMIT = 45;

    public static QueueUpdate of(List<HeldCheck> checks) {
        return new QueueUpdate(checks.stream()
                .filter(check -> check.attention() != null)
                .sorted(Comparator.comparing(
                        check -> OffsetDateTime.parse(check.attention().at())))
                .limit(LIMIT)
                .map(Waiting::of)
                .toList());
    }

    // read from the network
    public void validate() {
        if (queue.size() > LIMIT) {
            throw new IllegalArgumentException("too many players");
        }
        queue.forEach(waiting -> {
            Objects.requireNonNull(waiting.playerNick(), "playerNick");
            Objects.requireNonNull(waiting.url(), "url");
            Objects.requireNonNull(waiting.checkId(), "checkId");
            Objects.requireNonNull(waiting.reason(), "reason");
            OffsetDateTime.parse(waiting.since());
            if (waiting.claim() != null) {
                waiting.claim().validate();
            }
        });
    }

    public record Waiting(
            UUID checkId,
            String playerNick,
            @Nullable UUID playerUuid,
            String url,
            @Nullable String server,
            String reason,
            String since,
            @Nullable HeldCheck.Claim claim) {
        private static Waiting of(HeldCheck check) {
            return new Waiting(
                    check.checkId(),
                    check.playerNick(),
                    check.playerUuid(),
                    check.url(),
                    check.server(),
                    check.attention().reason(),
                    check.attention().at(),
                    check.claim());
        }
    }
}
