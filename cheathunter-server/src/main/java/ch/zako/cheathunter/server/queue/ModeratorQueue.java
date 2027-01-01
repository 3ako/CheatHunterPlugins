package ch.zako.cheathunter.server.queue;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.platform.Travel;
import ch.zako.cheathunter.server.procedure.Procedure;
import jakarta.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.text.Component;

// only on the thread of GameServer.run
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModeratorQueue {
    private static final int REFRESH_SECONDS = 1;
    // the backend forgets a claim after 5 minutes
    private static final int RENEW_SECONDS = 120;

    GameServer server;
    BackendApi api;
    Messages messages;
    Procedure procedure;
    QueueMenu menu;
    ModeratorTrips trips;

    @Getter
    @Accessors(fluent = true)
    QueueTexts texts;

    // null: off in the settings
    @Nullable QueueBar bar;

    // checks released here, the list may still name them
    Set<UUID> released = new HashSet<>();

    // null: the backend has no queue
    @NonFinal
    @Nullable List<Waiting> queue;

    public ModeratorQueue(
            GameServer server,
            BackendApi api,
            Messages messages,
            Procedure procedure,
            QueueMenu menu,
            Travel travel,
            boolean showsBar) {
        this.server = server;
        this.api = api;
        this.messages = messages;
        this.procedure = procedure;
        this.menu = menu;
        trips = new ModeratorTrips(server, api, messages, travel, this::allowed);
        texts = new QueueTexts(messages);
        bar = showsBar ? new QueueBar(server, messages, this::allowed) : null;
        procedure.onChange(id -> {
            ServerPlayer player = server.player(id);
            if (player != null) {
                showBar(player);
            }
        });
        // the waiting time in an open menu
        server.repeat(REFRESH_SECONDS, () -> {
            if (!waiting().isEmpty()) {
                menu.refresh(this);
            }
        });
        server.repeat(RENEW_SECONDS, this::renew);
    }

    public List<Waiting> waiting() {
        return queue == null
                ? List.of()
                : queue.stream()
                        .filter(waiting -> !released.contains(waiting.checkId()))
                        .toList();
    }

    // asked at every click as well: the permission may be gone, or the moderator is being checked
    public boolean allowed(ServerPlayer player) {
        return player.hasPermission(Procedure.PERMISSION) && !procedure.checks(player.id());
    }

    public void update(QueueUpdate update) {
        // a proxy repeats it for servers that nobody was on
        if (update.queue().equals(queue)) {
            return;
        }
        boolean first = queue == null;
        queue = update.queue();
        if (first) {
            procedure.queueStarted();
        }
        List<UUID> checks = queue.stream().map(Waiting::checkId).toList();
        released.retainAll(checks);
        trips.keep(checks);
        trips.meet(waiting());
        show();
    }

    // the key: everybody is let go
    public void refused() {
        queue = null;
        procedure.queueStopped();
        trips.keep(List.of());
        show();
    }

    public void joined(ServerPlayer player) {
        showBar(player);
        trips.arrived(player);
        trips.meet(waiting());
    }

    public void left(ServerPlayer player) {
        trips.left(player);
        if (bar != null) {
            bar.hide(player);
        }
    }

    public void stop() {
        menu.closeAll();
        if (bar != null) {
            bar.close();
        }
    }

    private void show() {
        menu.refresh(this);
        if (bar != null) {
            bar.update(waiting().stream()
                    .filter(waiting -> waiting.claim() == null)
                    .count());
        }
    }

    private void showBar(ServerPlayer player) {
        if (bar != null) {
            bar.show(player);
        }
    }

    private void renew() {
        for (Waiting waiting : waiting()) {
            ServerPlayer moderator = trips.moderator(waiting);
            if (moderator != null && allowed(moderator)) {
                server.warnOnFailure(
                        api.claim(waiting.checkId(), moderator),
                        "The claim of " + waiting.playerNick() + " was not renewed");
            }
        }
    }

    public void open(ServerPlayer moderator) {
        if (!allowed(moderator) || queue == null) {
            moderator.send(messages.queue().unavailable());
        } else if (waiting().isEmpty()) {
            moderator.send(messages.queue().empty());
        } else {
            menu.open(moderator, this);
        }
    }

    public void take(ServerPlayer moderator, Waiting waiting) {
        if (!trips.knowsPlace(waiting)) {
            moderator.send(Messages.forPlayer(messages.queue().noPlace(), waiting.playerNick()));
            return;
        }
        api.claim(waiting.checkId(), moderator)
                .whenCompleteAsync(
                        (other, error) -> {
                            Component answer = messages.claimAnswer(waiting.playerNick(), other, error);
                            if (answer == null) {
                                trips.go(moderator, waiting);
                            } else {
                                moderator.send(answer);
                            }
                        },
                        server::run);
    }

    public void link(ServerPlayer moderator, Waiting waiting) {
        moderator.send(messages.page(waiting.url()));
    }

    public void release(ServerPlayer moderator, Waiting waiting) {
        if (waiting.claim() != null && !waiting.claim().by(moderator.id())) {
            moderator.send(
                    messages.foreignCheck(waiting.playerNick(), waiting.claim().moderatorName()));
            return;
        }
        released.add(waiting.checkId());
        show();
        if (procedure.release(waiting.checkId(), moderator)) {
            moderator.send(Messages.forPlayer(messages.released(), waiting.playerNick()));
        } else {
            releaseElsewhere(moderator, waiting);
        }
    }

    private void releaseElsewhere(ServerPlayer moderator, Waiting waiting) {
        api.releaseCheck(waiting.checkId(), ReleaseCheck.RELEASED)
                .whenCompleteAsync(
                        (done, error) -> {
                            if (error == null) {
                                server.logger().info("{} was released by {}", waiting.playerNick(), moderator.nick());
                                moderator.send(Messages.forPlayer(messages.released(), waiting.playerNick()));
                            } else {
                                released.remove(waiting.checkId());
                                show();
                                moderator.send(messages.unavailable());
                            }
                        },
                        server::run);
    }
}
