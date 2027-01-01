package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.platform.GameServer;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.With;
import lombok.experimental.FieldDefaults;

// checks that are over here: kept until the backend knows, a list may still name them
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ReleaseOutbox {
    GameServer server;
    Supplier<CheckBackend> backend;
    Map<UUID, Ended> ended = new HashMap<>();
    Set<UUID> sending = new HashSet<>();

    void sendAll() {
        List.copyOf(ended.keySet()).forEach(this::send);
    }

    // before sendAll
    void takeOver(ReleaseOutbox old) {
        ended.putAll(old.ended);
        old.ended.clear();
    }

    boolean contains(UUID check) {
        return ended.containsKey(check);
    }

    void forget(UUID check) {
        ended.remove(check);
    }

    // listed: the backend has named this check in a list
    void add(UUID player, UUID check, boolean listed, String reason) {
        ended.put(check, new Ended(player, reason, listed, false));
        send(check);
    }

    // about: null for everybody
    void compare(Set<UUID> listed, @Nullable UUID about) {
        Map.copyOf(ended).forEach((check, end) -> {
            if (listed.contains(check)) {
                ended.put(check, end.withListed(true));
                send(check);
            } else if (end.listed() && end.delivered() && (about == null || about.equals(end.player()))) {
                ended.remove(check);
            }
        });
    }

    private void send(UUID check) {
        send(check, true);
    }

    private void send(UUID check, boolean firstTry) {
        Ended end = ended.get(check);
        if (end == null || !sending.add(check)) {
            return;
        }
        backend.get()
                .release(check, end.reason())
                .whenCompleteAsync(
                        (done, error) -> {
                            if (error == null || BackendApi.refusal(error) != null) {
                                sending.remove(check);
                                if (error == null) {
                                    ended.computeIfPresent(check, (id, sent) -> sent.withDelivered(true));
                                } else {
                                    server.logger()
                                            .warn("The end of check {} was refused: {}", check, error.toString());
                                }
                                return;
                            }
                            server.retry(firstTry, "The end of check " + check + " was not sent", error, () -> {
                                sending.remove(check);
                                send(check, false);
                            });
                        },
                        server::run);
    }

    @With
    private record Ended(UUID player, String reason, boolean listed, boolean delivered) {}
}
