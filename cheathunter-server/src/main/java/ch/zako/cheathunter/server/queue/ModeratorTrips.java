package ch.zako.cheathunter.server.queue;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.platform.Travel;
import jakarta.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ModeratorTrips {
    private static final int TRAVEL_SECONDS = 15;

    GameServer server;
    BackendApi api;
    Messages messages;
    Travel travel;
    Predicate<ServerPlayer> allowed;

    // came to this server just now, maybe for a player they have taken
    Map<UUID, Object> arrived = new HashMap<>();
    // by check: claims whose moderator is already with the player
    Map<UUID, HeldCheck.Claim> met = new HashMap<>();
    // by check: the last try to go to its player
    Map<UUID, Object> trips = new HashMap<>();

    void arrived(ServerPlayer player) {
        Object mark = new Object();
        arrived.put(player.id(), mark);
        server.later(TRAVEL_SECONDS, () -> arrived.remove(player.id(), mark));
    }

    void left(ServerPlayer player) {
        arrived.remove(player.id());
    }

    void keep(Collection<UUID> checks) {
        met.keySet().retainAll(checks);
    }

    void meet(List<Waiting> queue) {
        for (Waiting waiting : queue) {
            ServerPlayer moderator = moderator(waiting);
            ServerPlayer target = moderator == null ? null : target(waiting);
            if (target == null || waiting.claim().equals(met.put(waiting.checkId(), waiting.claim()))) {
                continue;
            }
            // who was here before the claim went to the player by the click
            if (arrived.containsKey(moderator.id()) && allowed.test(moderator)) {
                moderator.teleport(target);
            }
        }
    }

    // null: nobody has taken the player, or the moderator is not on this server
    @Nullable ServerPlayer moderator(Waiting waiting) {
        UUID id = waiting.claim() == null ? null : waiting.claim().moderator();
        return id == null ? null : server.player(id);
    }

    boolean knowsPlace(Waiting waiting) {
        return target(waiting) != null || waiting.server() != null;
    }

    @Nullable private ServerPlayer target(Waiting waiting) {
        ServerPlayer player = waiting.playerUuid() == null ? null : server.player(waiting.playerUuid());
        return player == null ? server.player(waiting.playerNick()) : player;
    }

    void go(ServerPlayer moderator, Waiting waiting) {
        ServerPlayer target = target(waiting);
        if (target != null) {
            moderator.teleport(target);
            return;
        }
        // left while the claim was on its way
        if (waiting.server() == null) {
            moderator.send(Messages.forPlayer(messages.queue().noPlace(), waiting.playerNick()));
            unclaim(waiting, moderator);
            return;
        }
        Object trip = new Object();
        trips.put(waiting.checkId(), trip);
        travel.go(moderator, waiting.server());
        server.later(TRAVEL_SECONDS, () -> {
            if (!trips.remove(waiting.checkId(), trip)) {
                return;
            }
            ServerPlayer stayed = server.player(moderator.id());
            if (stayed == null || target(waiting) != null) {
                return;
            }
            stayed.send(Messages.fill(
                    Messages.forPlayer(messages.queue().notMoved(), waiting.playerNick()),
                    "server",
                    Messages.plain(waiting.server())));
            unclaim(waiting, stayed);
        });
    }

    private void unclaim(Waiting waiting, ServerPlayer moderator) {
        server.warnOnFailure(
                api.unclaim(waiting.checkId(), moderator),
                "The claim of " + waiting.playerNick() + " was not taken back");
    }
}
