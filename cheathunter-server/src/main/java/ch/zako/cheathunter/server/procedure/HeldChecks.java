package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.hold.HeldCheck;
import jakarta.annotation.Nullable;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

// what the backend holds: all of it, or behind a proxy only the players of this server
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class HeldChecks {
    ReleaseOutbox outbox;

    @NonFinal
    List<HeldCheck> checks = List.of();

    // false: the backend has sent no list, only this server knows whom it holds
    @NonFinal
    @Getter
    @Accessors(fluent = true)
    boolean listed;

    @NonFinal
    boolean linked = true;

    @NonFinal
    @Getter
    @Accessors(fluent = true)
    boolean network;

    void received(boolean up) {
        listed = true;
        linked = up;
    }

    void linkDown() {
        linked = false;
    }

    boolean linkLost() {
        return listed && !linked;
    }

    // false: there was no list before
    boolean dropList() {
        boolean before = listed;
        listed = false;
        return before;
    }

    void clear() {
        checks = List.of();
    }

    // about: null for everybody; nick null: not on this server. Returns the checks the message may speak of
    List<HeldCheck> accept(@Nullable UUID about, @Nullable String nick, List<HeldCheck> sent) {
        network = about != null;
        if (!network) {
            checks = sent;
            return sent;
        }
        if (nick == null) {
            return List.of();
        }
        // the message has no say about anybody else
        List<HeldCheck> own =
                sent.stream().filter(check -> check.of(about, nick)).toList();
        forget(about, nick);
        checks = Stream.concat(checks.stream(), own.stream()).toList();
        return own;
    }

    void forget(UUID player, String nick) {
        checks = checks.stream().filter(check -> !check.of(player, nick)).toList();
    }

    // a player is held by the latest check only
    @Nullable HeldCheck latest(UUID player, String nick) {
        return open(player, nick)
                .max(Comparator.comparing(HeldChecks::createdAt))
                .orElse(null);
    }

    void releaseOlder(UUID player, HeldCheck than) {
        older(player, than).forEach(older -> outbox.add(player, older.checkId(), true, ReleaseCheck.RELEASED));
    }

    // with every other check of this player: none of them may freeze the player again
    void end(Checked check, String reason) {
        endOne(check, reason);
        others(check.player(), check.nick(), check.id())
                .forEach(other -> outbox.add(check.player(), other.checkId(), true, reason));
    }

    void endOne(Checked check, String reason) {
        if (check.held()) {
            outbox.add(check.player(), check.id(), check.client() != null, reason);
        }
    }

    private List<HeldCheck> older(UUID player, HeldCheck than) {
        return open(player, than.playerNick())
                .filter(other -> !other.checkId().equals(than.checkId()))
                .filter(other -> createdAt(other).isBefore(createdAt(than)))
                .toList();
    }

    private List<HeldCheck> others(UUID player, String nick, UUID check) {
        return open(player, nick)
                .filter(other -> !other.checkId().equals(check))
                .toList();
    }

    private Stream<HeldCheck> open(UUID player, String nick) {
        return checks.stream().filter(check -> check.of(player, nick) && !outbox.contains(check.checkId()));
    }

    private static OffsetDateTime createdAt(HeldCheck check) {
        return OffsetDateTime.parse(check.createdAt());
    }
}
