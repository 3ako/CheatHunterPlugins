package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import jakarta.annotation.Nullable;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class TimerBars {
    GameServer server;
    Messages messages;

    // null: no limit
    @Nullable static Countdown countdown(int seconds) {
        return seconds <= 0 ? null : new Countdown(seconds);
    }

    @Nullable TimerBar create(UUID player, String nick, Component text, @Nullable Countdown countdown) {
        if (countdown == null) {
            return null;
        }
        TimerBar timer = new TimerBar(server, messages, text, nick, countdown);
        timer.addViewer(player);
        return timer;
    }
}
