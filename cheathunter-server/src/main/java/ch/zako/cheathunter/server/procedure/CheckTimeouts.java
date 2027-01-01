package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import java.util.List;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CheckTimeouts {
    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    Supplier<CheckBackend> backend;
    CheckedPlayers players;
    PlayerScreen screen;
    HeldChecks held;
    CheckEnding ending;
    ModeratorCalls calls;
    Moderators moderators;

    void tick() {
        players.forEach(check -> {
            if (check.timer() == null || !check.timer().tick(!held.linkLost())) {
                return;
            }
            unlessElsewhere(check, true, () -> {
                if (check.waitsForModerator()) {
                    releaseUnlessStarted(check);
                } else {
                    timedOut(check);
                }
            });
        });
    }

    // word of a move may be lost: it needs another player here to come through
    private void unlessElsewhere(Checked check, boolean firstTry, Runnable action) {
        Checked now = players.sameTimer(check);
        if (now == null || now.clientStarted()) {
            return;
        }
        if (!held.network() || !check.held() || server.player(check.player()) != null) {
            action.run();
            return;
        }
        backend.get()
                .elsewhere(check.id())
                .whenCompleteAsync(
                        (elsewhere, error) -> {
                            if (error != null) {
                                server.retry(
                                        firstTry,
                                        check.nick() + " ran out of time, the proxy does not say where the player is",
                                        error,
                                        () -> unlessElsewhere(check, false, action));
                                return;
                            }
                            if (players.sameTimer(check) == null) {
                                return;
                            }
                            if (elsewhere) {
                                ending.drop(check.player());
                            } else {
                                action.run();
                            }
                        },
                        server::run);
    }

    // after a call the client may be running already without the plugin having heard of it
    private void releaseUnlessStarted(Checked check) {
        if (check.code() == null) {
            moderatorMissed(check);
            return;
        }
        backend.get()
                .status(check.id())
                .whenCompleteAsync(
                        (status, error) -> {
                            Checked now = players.stillExpired(check);
                            if (now == null) {
                                return;
                            }
                            if (error == null && started(status, now)) {
                                screen.clientStarted(check.player());
                            } else {
                                moderatorMissed(now);
                            }
                        },
                        server::run);
    }

    private void moderatorMissed(Checked check) {
        server.logger().info("No moderator came to {}, released", check.nick());
        // the code still works after a call
        if (check.code() != null) {
            ending.cancel(check);
        }
        ending.moderatorMissed(check);
    }

    private void timedOut(Checked check) {
        moderators.tell(check.timer().text());
        if (settings.timeoutCommands().isEmpty()) {
            calls.ask(check.player(), HeldCheck.Attention.TIMED_OUT);
            return;
        }
        if (!CommandNick.safe(check.nick())) {
            moderators.tell(Messages.forPlayer(messages.unsafeNick(), check.nick()));
            calls.ask(check.player(), HeldCheck.Attention.TIMED_OUT);
            return;
        }
        punishUnlessStarted(check, true);
    }

    // the plugin may not have heard of a client already running: the backend knows for sure
    private void punishUnlessStarted(Checked check, boolean firstTry) {
        backend.get()
                .status(check.id())
                .whenCompleteAsync(
                        (status, error) -> {
                            Checked now = players.stillExpired(check);
                            if (now == null) {
                                return;
                            }
                            if (error != null || held.linkLost()) {
                                server.retry(
                                        firstTry,
                                        check.nick() + " ran out of time, the check is not known yet",
                                        error,
                                        () -> punishUnlessStarted(check, false));
                            } else if (started(status, now)) {
                                screen.clientStarted(check.player());
                            } else if (status.failureCode() == null) {
                                punishUnlessBanned(now, firstTry);
                            }
                        },
                        server::run);
    }

    private void punishUnlessBanned(Checked check, boolean firstTry) {
        server.banned(check.player())
                .whenCompleteAsync(
                        (banned, error) -> {
                            Checked now = players.stillExpired(check);
                            if (now == null) {
                                return;
                            }
                            if (error == null) {
                                punish(now, banned);
                            } else {
                                server.retry(
                                        firstTry,
                                        check.nick() + " ran out of time, the ban is not known yet",
                                        error,
                                        () -> punishUnlessStarted(check, false));
                            }
                        },
                        server::run);
    }

    private static boolean started(CheckStatus status, Checked now) {
        return status.uploaded() || status.clientStarted() && !now.lost();
    }

    private void punish(Checked check, boolean banned) {
        BasicPlayer moderator = check.moderator();
        server.logger()
                .info(
                        "{} ran out of time, checked by {}, timeout-commands: {}",
                        check.nick(),
                        moderator.nick(),
                        banned ? "skipped, banned by hand" : "run");
        ending.cancel(check);
        ending.punish(check, moderator, banned ? List.of() : settings.timeoutCommands());
        ending.end(check, moderator, CheckEndEvent.Reason.TIMED_OUT);
    }
}
