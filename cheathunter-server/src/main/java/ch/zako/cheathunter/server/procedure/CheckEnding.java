package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CheckEnding {
    GameServer server;
    Messages messages;
    Supplier<CheckBackend> backend;
    CheckedPlayers players;
    PlayerScreen screen;
    ReturnCountdowns returns;
    HeldChecks held;
    OutcomeCommands outcomeCommands;
    Moderators moderators;
    CheckJournal journal;

    // punished, but still on the server
    Consumer<ServerPlayer> stayed;

    void moderatorMissed(Checked check) {
        free(check.player());
        moderators.tell(Messages.forPlayer(messages.moderatorMissed(), check.nick()));
        end(check, check.moderator(), CheckEndEvent.Reason.NO_MODERATOR);
    }

    void releaseBy(Checked check, ServerPlayer moderator) {
        server.logger().info("{} was released by {}", check.nick(), moderator.nick());
        free(check.player());
        end(check, Moderators.basic(moderator), CheckEndEvent.Reason.RELEASED);
    }

    void uploaded(Checked check) {
        free(check.player());
        moderators.tell(Messages.forPlayer(messages.released(), check.nick()));
        held.end(check, "uploaded");
        journal.ended(check, check.moderator(), CheckEndEvent.Reason.RELEASED, null);
    }

    // the site has already closed the check
    void pcRecentlyChecked(UUID checkId, @Nullable String earlierUrl) {
        Checked check = players.byCheck(checkId);
        if (check == null) {
            return;
        }
        free(check.player());
        moderators.tell(Messages.forPlayer(messages.pcRecentlyChecked(), check.nick()));
        moderators.tell(earlierUrl == null ? messages.page(check.page()) : messages.earlierPage(earlierUrl));
        end(check, check.moderator(), CheckEndEvent.Reason.PC_RECENTLY_CHECKED, earlierUrl);
    }

    // the backend does not hold the player any more
    void gone(Checked check) {
        free(check.player());
        moderators.tell(Messages.forPlayer(messages.released(), check.nick()));
        journal.ended(check, check.moderator(), CheckEndEvent.Reason.RELEASED, null);
    }

    // another server holds the player and runs the timer now
    void drop(UUID id) {
        Checked check = players.get(id);
        if (check == null || !check.held()) {
            return;
        }
        players.remove(id);
        journal.write(check, "moved");
    }

    private void free(UUID id) {
        players.remove(id);
        ServerPlayer player = server.player(id);
        if (player != null) {
            screen.closeDialog(player);
            returns.giveBack(player);
            player.send(messages.playerReleased());
        }
    }

    void punish(Checked check, BasicPlayer moderator, List<String> commands) {
        close(check.player());
        outcomeCommands.run(check.id(), check.nick(), moderator, commands);
    }

    void close(UUID id) {
        players.remove(id);
        // a ban kicks the player: a teleport begun before it would be lost together with the return place
        server.later(1, () -> {
            ServerPlayer player = server.player(id);
            if (player != null) {
                screen.closeDialog(player);
                stayed.accept(player);
            }
        });
    }

    // a held check ends with its release
    void cancel(Checked check) {
        if (!check.held()) {
            ServerPlayer moderator = server.player(check.moderator().id());
            backend.get().cancel(moderator == null ? server.console() : moderator, check.id());
        }
    }

    void end(Checked check, BasicPlayer moderator, CheckEndEvent.Reason reason) {
        end(check, moderator, reason, null);
    }

    private void end(Checked check, BasicPlayer moderator, CheckEndEvent.Reason reason, @Nullable String earlierUrl) {
        held.end(check, reason.name().toLowerCase(Locale.ROOT));
        journal.ended(check, moderator, reason, earlierUrl);
    }
}
