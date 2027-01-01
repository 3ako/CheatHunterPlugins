package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ModeratorCalls {
    GameServer server;
    ProcedureSettings settings;
    List<String> commands;
    Messages messages;
    Supplier<CheckBackend> backend;
    CheckedPlayers players;
    PlayerScreen screen;
    TimerBars timers;
    Moderators moderators;
    // by player: the backend does not know of them yet
    Map<UUID, Call> calls = new HashMap<>();

    // false: only this server knows who waits for a moderator
    @NonFinal
    boolean queueRuns;

    void call(ServerPlayer player) {
        if (!players.waitsForClient(player.id())) {
            return;
        }
        if (!players.get(player.id()).canCall()) {
            player.send(messages.callEarly());
            return;
        }
        Checked check = players.update(player.id(), Checked::calledModerator);
        screen.closeDialog(player);
        player.send(messages.callSent());
        screen.sendCode(player, check.code());
        moderators.tell(Messages.forPlayer(messages.moderatorCalled(), player.nick()));
        await(player.id());
        ask(player.id(), HeldCheck.Attention.CANT_DOWNLOAD);
    }

    void offerLater(Checked started, int seconds) {
        if (seconds <= 0) {
            return;
        }
        UUID id = started.player();
        server.later(seconds, () -> {
            Checked check = players.same(started);
            if (check == null || check.canCall()) {
                return;
            }
            players.update(id, Checked::offeredCall);
            ServerPlayer player = server.player(id);
            if (player != null && check.waitsForClient()) {
                screen.sendCallButton(player);
                screen.reopen(player);
            }
        });
    }

    // the check broke off and the player may not be able to go on
    void brokeOff(UUID id) {
        ServerPlayer player = server.player(id);
        if (player != null) {
            screen.closeDialog(player);
            player.send(messages.callSent());
        }
        Checked check = players.update(id, Checked::brokenOff);
        moderators.tell(Messages.forPlayer(messages.moderatorNeeded(), check.nick()));
        await(id);
        ask(id, HeldCheck.Attention.BROKE_OFF);
    }

    void await(UUID id) {
        Checked check = players.get(id);
        check.closeTimer();
        TimerBar timer = timers.create(
                id, check.nick(), messages.timerModerator(), TimerBars.countdown(settings.moderatorWaitSeconds()));
        players.update(id, old -> old.waitingWith(timer)).showTimer();
        if (timer != null) {
            String command = "/" + commands.get(0) + " take " + check.nick();
            moderators.tell(messages.moderatorTake().clickEvent(ClickEvent.runCommand(command)));
        }
    }

    void ask(UUID id, String reason) {
        calls.keySet().removeIf(player -> !players.contains(player));
        calls.put(id, new Call(players.get(id).id(), reason));
        send(id);
    }

    // the list of checks comes before the first queue: players held by it already wait
    void queueStarted() {
        queueRuns = true;
        List.copyOf(calls.keySet()).forEach(this::send);
    }

    void queueStopped() {
        queueRuns = false;
    }

    // sent until the backend takes it, unless the check is over
    private void send(UUID id) {
        send(id, true);
    }

    private void send(UUID id, boolean firstTry) {
        Call call = calls.get(id);
        if (call == null || !queueRuns) {
            return;
        }
        Checked now = players.get(id);
        if (now == null || !now.id().equals(call.check()) || now.clientStarted()) {
            calls.remove(id);
            return;
        }
        backend.get()
                .askForModerator(call.check(), call.reason())
                .whenCompleteAsync(
                        (done, error) -> {
                            if (error == null) {
                                calls.remove(id, call);
                            } else if (BackendApi.refusal(error) != null) {
                                calls.remove(id, call);
                                server.logger()
                                        .warn("The call for check {} was refused: {}", call.check(), error.toString());
                            } else {
                                String problem = "The call for check " + call.check() + " was not sent";
                                server.retry(firstTry, problem, error, () -> {
                                    if (calls.get(id) == call) {
                                        send(id, false);
                                    }
                                });
                            }
                        },
                        server::run);
    }

    @Nullable Component take(String nick, ServerPlayer moderator) {
        Checked check = players.byNick(nick);
        if (check == null) {
            return Messages.forPlayer(messages.notChecked(), nick);
        }
        UUID id = check.player();
        if (Moderators.checksThemselves(check, moderator)) {
            return moderators.foreignCheck(check);
        }
        if (queueRuns) {
            claim(check, moderator);
            return null;
        }
        if (!check.waitsForModerator()) {
            return Messages.forPlayer(messages.moderatorNotCalled(), check.nick());
        }
        check.closeTimer();
        players.update(id, old -> old.takenBy(Moderators.basic(moderator)));
        moderators.tellTook(check.nick(), moderator.nick());
        return null;
    }

    // the list then tells every server who has the player
    private void claim(Checked check, ServerPlayer moderator) {
        backend.get()
                .claim(check.id(), moderator)
                .whenCompleteAsync(
                        (other, error) -> {
                            Component answer = messages.claimAnswer(check.nick(), other, error);
                            if (answer != null) {
                                moderator.send(answer);
                            }
                        },
                        server::run);
    }

    void claimed(UUID id, HeldCheck now) {
        Checked check = players.get(id);
        if (check == null || Objects.equals(now.claim(), check.claim())) {
            return;
        }
        if (now.claim() == null) {
            players.update(id, old -> old.unclaimed(Moderators.owner(now)));
            boolean waits = now.attention() != null && !now.attention().reason().equals(HeldCheck.Attention.TIMED_OUT);
            if (waits && check.needsModerator()) {
                await(id);
            }
            return;
        }
        check.closeTimer();
        BasicPlayer moderator = Moderators.owner(now.claim());
        players.update(id, old -> old.claimedBy(moderator, now.claim()));
        moderators.tellTook(check.nick(), moderator.nick());
    }

    private record Call(UUID check, String reason) {}
}
