package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.Bar;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class TimerBar {
    GameServer server;
    Messages messages;
    Component running;
    String nick;
    Countdown countdown;
    Bar bar;
    Set<UUID> viewers = new HashSet<>();

    @NonFinal
    boolean clientStarted;

    // no link to the backend: nobody could tell that the client has started
    @NonFinal
    boolean linkLost;

    // what the bar says now
    @NonFinal
    State shown;

    TimerBar(GameServer server, Messages messages, Component running, String nick, Countdown countdown) {
        this.server = server;
        this.messages = messages;
        this.running = running;
        this.nick = nick;
        this.countdown = countdown;
        bar = server.createBar();
    }

    void addViewer(UUID id) {
        viewers.add(id);
    }

    Component change(Consumer<Countdown> change) {
        change.accept(countdown);
        show();
        return text();
    }

    void clientStarted() {
        clientStarted = true;
        show();
    }

    boolean tick(boolean linked) {
        linkLost = !linked;
        boolean expired = linked && !clientStarted && countdown.tick();
        show();
        return expired;
    }

    boolean expired() {
        return countdown.left() == 0;
    }

    // viewers may have rejoined since the last call
    void show() {
        State now = new State(countdown.left(), countdown.total(), paused(), clientStarted);
        if (!now.equals(shown)) {
            shown = now;
            bar.update(
                    text(),
                    clientStarted ? BossBar.Color.GREEN : paused() ? BossBar.Color.WHITE : BossBar.Color.YELLOW,
                    clientStarted ? 1 : (double) countdown.left() / countdown.total());
        }
        viewers.stream().map(server::player).filter(Objects::nonNull).forEach(bar::show);
    }

    void hide(ServerPlayer player) {
        bar.hide(player);
    }

    void close() {
        bar.close();
    }

    Component text() {
        Component time = Component.text("%d:%02d".formatted(countdown.left() / 60, countdown.left() % 60));
        return Messages.fill(Messages.forPlayer(state(), nick), "time", time);
    }

    private boolean paused() {
        return linkLost || countdown.paused();
    }

    private Component state() {
        if (clientStarted) {
            return messages.timerClientStarted();
        }
        if (countdown.left() == 0) {
            return messages.timerExpired();
        }
        return paused() ? messages.timerPaused() : running;
    }

    private record State(int left, int total, boolean paused, boolean clientStarted) {}
}
