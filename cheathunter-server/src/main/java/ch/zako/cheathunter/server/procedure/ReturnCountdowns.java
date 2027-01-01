package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ReturnCountdowns {
    GameServer server;
    Messages messages;
    HoldingPlace place;
    int seconds;
    Map<UUID, Countdown> returning = new HashMap<>();

    void giveBack(ServerPlayer player) {
        if (seconds > 0 && place.canGiveBack(player)) {
            Countdown countdown = new Countdown(seconds);
            returning.put(player.id(), countdown);
            show(player, countdown);
        } else {
            place.giveBack(player);
        }
    }

    void stop(ServerPlayer player) {
        if (returning.remove(player.id()) != null) {
            player.clearTitle();
        }
    }

    // by someone else: where they are now is where they want to be
    void teleported(ServerPlayer player) {
        if (returning.containsKey(player.id())) {
            stop(player);
            place.forget(player);
        }
    }

    void left(ServerPlayer player) {
        returning.remove(player.id());
    }

    void tick() {
        Map.copyOf(returning).forEach((id, countdown) -> {
            ServerPlayer player = server.player(id);
            if (player == null) {
                returning.remove(id);
            } else if (countdown.tick()) {
                stop(player);
                place.giveBack(player);
            } else {
                show(player, countdown);
            }
        });
    }

    private void show(ServerPlayer player, Countdown countdown) {
        player.countdownTitle(
                Messages.fill(messages.returnTitle(), "seconds", Component.text(countdown.left())),
                messages.returnSubtitle());
    }
}
