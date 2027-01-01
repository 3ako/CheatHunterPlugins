package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import jakarta.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheckToggle {
    private static final String EXEMPT = "cheathunter.exempt";

    GameServer server;
    BackendApi api;
    Messages messages;
    Procedure procedure;
    Replies replies;
    String command;
    // the backend has not answered yet
    Set<UUID> starting = new HashSet<>();

    @NonFinal
    int asked;

    // a reload now would lose a check
    public boolean busy() {
        return asked > 0 || !starting.isEmpty() || !procedure.nicks().isEmpty();
    }

    void toggle(ServerPlayer moderator, String nick, String label) {
        Component released = procedure.release(nick, moderator);
        if (released != null) {
            moderator.send(released);
            return;
        }
        start(moderator, nick, label, false);
    }

    @Nullable public Component again(String nick, ServerPlayer moderator) {
        start(moderator, nick, command, true);
        return null;
    }

    private void start(ServerPlayer moderator, String nick, String label, boolean again) {
        ServerPlayer player = server.player(nick);
        if (player == null) {
            moderator.send(messages.playerNotFound());
            return;
        }
        if (player.hasPermission(EXEMPT)) {
            moderator.send(Messages.forPlayer(messages.playerExempt(), player.nick()));
            return;
        }
        Component foreign = procedure.foreign(player.id(), moderator);
        if (foreign != null) {
            moderator.send(foreign);
            return;
        }
        boolean hold = procedure.holds();
        CompletableFuture<StartedCheck> reply = api.startCheck(player, moderator, again, hold);
        asked++;
        reply.whenCompleteAsync((started, error) -> asked--, server::run);
        replies.answer(moderator, reply, started -> {
            moderator.send(Messages.forPlayer(status(started), player.nick()));
            hints(started, player.nick(), label).forEach(hint -> moderator.send(hint));
            procedure.start(started, player.id(), player.nick(), moderator, Release.BY_MODERATOR, hold);
        });
    }

    public CompletableFuture<StartedCheck> startAutomatic(ServerPlayer player, Release release) {
        UUID id = player.id();
        String nick = player.nick();
        if (player.hasPermission(EXEMPT)) {
            return CompletableFuture.failedFuture(new IllegalStateException(nick + " has " + EXEMPT));
        }
        // an anticheat flags many times in a row, each new check would replace the code
        if (procedure.checks(id) || !starting.add(id)) {
            return CompletableFuture.failedFuture(new IllegalStateException(nick + " is already being checked"));
        }
        boolean hold = procedure.holds();
        return api.startCheck(player, null, false, hold)
                .whenCompleteAsync(
                        (started, error) -> {
                            starting.remove(id);
                            if (error != null) {
                                server.logger().warn("Automatic check of {} did not start: {}", nick, error.toString());
                                return;
                            }
                            procedure.tellModerators(Messages.forPlayer(messages.automaticCheck(), nick));
                            hints(started, nick, command).forEach(procedure::tellModerators);
                            procedure.start(started, id, nick, null, release, hold);
                        },
                        server::run);
    }

    private List<Component> hints(StartedCheck started, String nick, String label) {
        Component page = messages.page(started.url());
        if (!procedure.enabled()) {
            return List.of(page);
        }
        // suggested, not run: a click on an old line would start a new check
        String release = "/" + label + " " + nick;
        return List.of(
                page,
                Messages.fill(messages.release(), "command", Component.text(release))
                        .clickEvent(ClickEvent.suggestCommand(release)));
    }

    private Component status(StartedCheck started) {
        if (started.code() == null) {
            return messages.alreadyConnected();
        }
        Component message = started.repeated() ? messages.alreadyRunning() : messages.created();
        return Messages.fill(message, "code", Messages.copyable(started.code()));
    }
}
