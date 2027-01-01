package ch.zako.cheathunter.server.queue;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.Bar;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QueueBar {
    GameServer server;
    Messages messages;
    Predicate<ServerPlayer> allowed;
    Bar bar;

    @NonFinal
    long free;

    QueueBar(GameServer server, Messages messages, Predicate<ServerPlayer> allowed) {
        this.server = server;
        this.messages = messages;
        this.allowed = allowed;
        bar = server.createBar();
    }

    void update(long count) {
        if (count != free) {
            free = count;
            bar.update(Messages.fill(messages.queue().bar(), "count", Component.text(free)), BossBar.Color.YELLOW, 1);
        }
        server.players().forEach(this::show);
    }

    void show(ServerPlayer player) {
        if (free > 0 && allowed.test(player)) {
            bar.show(player);
        } else {
            bar.hide(player);
        }
    }

    void hide(ServerPlayer player) {
        bar.hide(player);
    }

    void close() {
        bar.close();
    }
}
