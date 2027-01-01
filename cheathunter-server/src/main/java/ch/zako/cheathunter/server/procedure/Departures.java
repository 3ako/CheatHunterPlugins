package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class Departures {
    private static final String UPLOADED = "the files are in";
    // a ban may be written a little after its kick
    private static final int BAN_SECONDS = 3;
    // longer than an answer about a new check takes
    private static final int JUST_QUIT_SECONDS = 15;

    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    Supplier<CheckBackend> backend;
    CheckedPlayers players;
    HeldChecks held;
    CheckEnding ending;
    QuitPunisher quits;
    Moderators moderators;
    CheckJournal journal;
    // left this server while being checked
    Set<UUID> away = new HashSet<>();
    // a check asked for before the quit may still start
    Set<UUID> justQuit = new HashSet<>();
    // gone, maybe because of a ban
    Set<UUID> maybeBanned = new HashSet<>();
    // quit, and the moderators already know that only they can punish
    Set<UUID> forModerators = new HashSet<>();

    // true: left while being checked
    boolean cameBack(UUID id) {
        justQuit.remove(id);
        forModerators.remove(id);
        return away.remove(id);
    }

    void tellBack(String nick) {
        moderators.tell(Messages.forPlayer(messages.playerBack(), nick));
    }

    void left(ServerPlayer player, @Nullable String kickReason, boolean quit) {
        UUID id = player.id();
        Checked check = players.get(id);
        if (check != null && (quit || kickReason != null)) {
            quits.quit(player.nick());
        }
        if (held.network()) {
            held.forget(id, player.nick());
        }
        players.hideTimers(player);
        if (check != null) {
            away.add(id);
            moderators.tell(
                    kickReason == null
                            ? Messages.forPlayer(messages.playerLeft(), player.nick())
                            : Messages.fill(
                                    Messages.forPlayer(messages.playerKicked(), player.nick()),
                                    "reason",
                                    Component.text(kickReason)));
            journal.quit(player);
        }
        if (quit) {
            quit(id);
        } else if (kickReason != null) {
            quitUnlessBanned(id);
        }
    }

    private void quitUnlessBanned(UUID id) {
        Checked check = players.get(id);
        if (check == null) {
            quit(id);
            return;
        }
        if (quits.takeBanByHand(check.nick())) {
            end(check, QuitPunisher.BANNED);
            return;
        }
        // a kick on this server is followed by the word of the proxy
        if (!maybeBanned.add(id)) {
            return;
        }
        CompletableFuture<String> others = quits.excuse(check.nick());
        server.later(BAN_SECONDS, () -> {
            maybeBanned.remove(id);
            Checked now = players.same(check);
            if (now == null) {
                return;
            }
            if (quits.takeBanByHand(now.nick())) {
                end(now, QuitPunisher.BANNED);
            } else {
                quit(now, others);
            }
        });
    }

    // the check of a player who is not here has just started
    void startedAway(UUID id) {
        if (!justQuit.remove(id)) {
            return;
        }
        if (settings.quitCommandsBehindProxy()) {
            end(players.get(id), "the check had not started yet");
        } else {
            quit(id);
        }
    }

    // word from the proxy: the quit from this server may still be ahead
    void leftNetwork(UUID id, boolean quit) {
        Consumer<UUID> action = quit ? this::quitUnlessBanned : ending::drop;
        if (server.player(id) == null) {
            action.accept(id);
            return;
        }
        server.later(1, () -> {
            if (server.player(id) == null) {
                action.accept(id);
            }
        });
    }

    void quit(UUID id) {
        Checked check = players.get(id);
        if (check == null) {
            justQuit.add(id);
            server.later(JUST_QUIT_SECONDS, () -> justQuit.remove(id));
            return;
        }
        quit(check, quits.excuse(check.nick()));
    }

    private void quit(Checked check, CompletableFuture<String> others) {
        // the plugin may not have heard yet that the files are sent
        CompletableFuture<CheckStatus> known = held.linkLost()
                ? CompletableFuture.completedFuture(null)
                : backend.get().status(check.id());
        known.whenCompleteAsync(
                (status, error) -> {
                    Checked now = players.same(check);
                    if (now != null) {
                        boolean uploaded = now.client() == HeldCheck.Client.DONE || status != null && status.uploaded();
                        String excuse = uploaded ? UPLOADED : quits.doubt(status);
                        if (excuse == null && !quits.canPunish(now)) {
                            keepUnlessBanned(now);
                            return;
                        }
                        end(now, excuse == null ? others : CompletableFuture.completedFuture(excuse));
                    }
                },
                server::run);
    }

    private void keepUnlessBanned(Checked check) {
        server.banned(check.player())
                .whenCompleteAsync(
                        (banned, error) -> {
                            Checked now = players.same(check);
                            if (now == null) {
                                return;
                            }
                            if (error != null) {
                                server.retry(() -> keepUnlessBanned(check));
                            } else if (banned) {
                                end(now, QuitPunisher.BANNED);
                            } else if (forModerators.add(now.player())) {
                                server.logger()
                                        .info(
                                                "{} quit during the check, the nick is not safe for quit-commands: the check goes on",
                                                now.nick());
                                moderators.tell(Messages.forPlayer(messages.unsafeNick(), now.nick()));
                            }
                        },
                        server::run);
    }

    private void end(Checked check, String excuse) {
        end(check, CompletableFuture.completedFuture(excuse));
    }

    // excuse: why quit-commands must not run
    private void end(Checked check, CompletableFuture<String> excuse) {
        BasicPlayer moderator = check.moderator();
        moderators.tell(Messages.forPlayer(messages.playerQuit(), check.nick()));
        ending.cancel(check);
        ending.close(check.player());
        excuse.thenAccept(reason -> quits.punish(check, reason));
        ending.end(check, moderator, CheckEndEvent.Reason.LEFT);
    }
}
