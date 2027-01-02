package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class HoldSync {
    // to find and open the program again
    private static final int LOST_SECONDS = 120;

    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    CheckedPlayers players;
    PlayerScreen screen;
    ReturnCountdowns returns;
    TimerBars timers;
    ReleaseOutbox outbox;
    HeldChecks held;
    CheckEnding ending;
    ModeratorCalls calls;
    Departures departures;
    ArrivalTimes arrivals = new ArrivalTimes();

    void update(HoldUpdate update) {
        if (update.link() == HoldUpdate.Link.REFUSED) {
            refused(update.player());
        } else if (update.checks() != null) {
            held.received(update.link() == HoldUpdate.Link.UP);
            sync(update.player(), update.checks(), update.arrived());
            if (update.left()) {
                departures.quit(update.player());
            } else if (update.arrived() && players.contains(update.player())) {
                departures.tellBack(players.get(update.player()).nick());
            }
        } else if (update.player() != null) {
            departures.leftNetwork(update.player(), update.left());
        } else {
            held.linkDown();
        }
    }

    // about: null for everybody
    private void refused(@Nullable UUID about) {
        if (held.dropList()) {
            server.logger().warn("CheatHunter refuses the server key, players are released");
        } else if (about == null) {
            return;
        }
        if (about == null) {
            held.clear();
            players.forEach(ending::gone);
            return;
        }
        ServerPlayer player = server.player(about);
        if (player != null) {
            held.forget(about, player.nick());
        }
        Checked check = players.get(about);
        if (check != null) {
            ending.gone(check);
        }
    }

    // about: null for everybody
    private void sync(@Nullable UUID about, List<HeldCheck> sent, boolean arrived) {
        ServerPlayer only = about == null ? null : server.player(about);
        List<HeldCheck> checks = held.accept(about, only == null ? null : only.nick(), sent);
        if (about != null && only == null) {
            return;
        }
        Map<UUID, HeldCheck> named = checks.stream()
                .collect(Collectors.toMap(HeldCheck::checkId, Function.identity(), (first, second) -> first));
        if (arrived) {
            forgetOld(about, named.keySet());
        }
        outbox.compare(named.keySet(), about);
        players.forEach(check -> {
            if (about == null || about.equals(check.player())) {
                compare(check, named.get(check.id()));
            }
        });
        if (checks.isEmpty()) {
            return;
        }
        for (ServerPlayer player : only == null ? server.players() : List.of(only)) {
            if (!players.contains(player.id()) && hold(player, arrived)) {
                screen.apply(player);
            }
        }
    }

    // what this server remembers of a player who was on another one
    private void forgetOld(UUID player, Set<UUID> listed) {
        Checked old = players.get(player);
        if (old == null || !old.held()) {
            return;
        }
        if (listed.contains(old.id())) {
            ending.drop(player);
        } else {
            ending.gone(old);
        }
    }

    // now: null if the list does not name the check
    private void compare(Checked check, @Nullable HeldCheck now) {
        if (now != null) {
            held.releaseOlder(check.player(), now);
            clientChanged(check, now);
            clientAway(check.player(), now);
            calls.claimed(check.player(), now);
        } else if (check.client() != null) {
            ending.gone(check);
        }
    }

    private void clientChanged(Checked check, HeldCheck now) {
        UUID id = check.player();
        if (now.client() == null || now.client() == check.client()) {
            return;
        }
        // the code of a lost client ran out: the timer goes on
        if (check.lost() && now.client() == HeldCheck.Client.FAILED && now.failureCode() == null) {
            return;
        }
        players.update(id, old -> old.clientNow(now.client()));
        switch (now.client()) {
            case CONNECTED, DONE -> {
                if (!check.clientStarted()) {
                    screen.clientStarted(id);
                }
                if (now.client() == HeldCheck.Client.DONE) {
                    uploaded(check.id());
                }
            }
            case LOST -> lost(check, now);
            case FAILED -> failed(check, now);
            case WAITING -> {}
        }
    }

    private void clientAway(UUID player, HeldCheck now) {
        Checked check = players.get(player);
        if (check != null && check.timer() != null) {
            check.timer().clientAway(now.clientAway());
        }
    }

    void uploaded(UUID checkId) {
        Checked check = players.byCheck(checkId);
        if (check != null && check.release() == Release.AFTER_UPLOAD) {
            ending.uploaded(check);
        }
    }

    private void failed(Checked check, HeldCheck now) {
        if (now.pcRecentlyChecked()) {
            ending.pcRecentlyChecked(check.id(), now.earlierUrl());
        } else if (check.called() && (now.failureCode() == null || now.cancelled() || now.attention() != null)) {
            // a moderator is on the way already, only the code is gone. A client that starts takes the call back
            players.update(check.player(), Checked::codeGone);
        } else if (check.code() != null ? now.failureCode() != null : check.clientStarted()) {
            // without a reason the code ran out before the start: the timer goes on. No code: already called
            calls.brokeOff(check.player());
        }
    }

    private void lost(Checked check, HeldCheck now) {
        UUID id = check.player();
        // after a call a loss means that the client did start
        if (check.waitsForModerator() && !check.called()) {
            return;
        }
        String code = now.code() == null ? check.issued() : now.code();
        if (code == null) {
            calls.brokeOff(id);
            return;
        }
        check.closeTimer();
        Countdown toStart = toStartAgain(check);
        TimerBar timer = timers.create(id, check.nick(), messages.timer(), toStart);
        players.update(id, old -> old.codeAgain(code, toStart, timer)).showTimer();
        ServerPlayer player = server.player(id);
        if (player != null) {
            player.updateCommands();
            screen.sendCode(player, code);
            screen.show(id);
        }
    }

    @Nullable private Countdown toStartAgain(Checked check) {
        int least = Math.min(LOST_SECONDS, settings.timerSeconds());
        // none: held anew after the time had run out
        Countdown toStart = check.toStart() == null ? TimerBars.countdown(least) : check.toStart();
        if (toStart != null) {
            toStart.resume(least);
        }
        return toStart;
    }

    // false: the backend does not hold this player
    boolean hold(ServerPlayer player, boolean arrived) {
        HeldCheck now = held.latest(player.id(), player.nick());
        if (now == null) {
            return false;
        }
        held.releaseOlder(player.id(), now);
        returns.stop(player);
        int callDelay = callDelay(now);
        Checked check = checked(player, now, callDelay, arrived);
        players.add(check);
        check.showTimer();
        calls.offerLater(check, callDelay);
        catchUp(check, now);
        clientAway(player.id(), now);
        calls.claimed(player.id(), now);
        return players.contains(player.id());
    }

    private Checked checked(ServerPlayer player, HeldCheck now, int callDelay, boolean arrived) {
        boolean noTimer =
                now.client() == HeldCheck.Client.FAILED || now.client() == HeldCheck.Client.LOST && now.code() == null;
        Countdown toStart = timedOut(now) ? null : TimerBars.countdown(timerSeconds(now, arrived));
        return Checked.builder()
                .player(player.id())
                .id(now.checkId())
                .page(now.url())
                .nick(player.nick())
                .moderator(Moderators.owner(now))
                .release(now.moderatorId() == null ? Release.AFTER_UPLOAD : Release.BY_MODERATOR)
                .startedAt(OffsetDateTime.parse(now.createdAt())
                        .atZoneSameInstant(ZoneId.systemDefault())
                        .toLocalDateTime())
                .code(now.code())
                .issued(now.code())
                .canCall(callDelay == 0)
                .called(called(now))
                .held(true)
                .toStart(toStart)
                .timer(noTimer ? null : timers.create(player.id(), player.nick(), messages.timer(), toStart))
                .build();
    }

    // what has happened to the check before this server held the player
    private void catchUp(Checked check, HeldCheck now) {
        boolean lost = now.client() == HeldCheck.Client.LOST && now.code() != null;
        boolean over = now.client() == HeldCheck.Client.FAILED;
        if (lost || over && !now.pcRecentlyChecked()) {
            players.update(check.player(), old -> old.clientNow(now.client()));
            if (over && !timedOut(now)) {
                calls.brokeOff(check.player());
            }
        } else {
            clientChanged(check, now);
        }
        if (called(now)) {
            calls.await(check.player());
        }
    }

    private static boolean timedOut(HeldCheck check) {
        return asksBecause(check, HeldCheck.Attention.TIMED_OUT);
    }

    private static boolean called(HeldCheck check) {
        return check.client() != HeldCheck.Client.FAILED
                && check.code() != null
                && asksBecause(check, HeldCheck.Attention.CANT_DOWNLOAD);
    }

    private static boolean asksBecause(HeldCheck check, String reason) {
        return check.attention() != null && check.attention().reason().equals(reason);
    }

    // after a restart of this server the time is given anew
    private int timerSeconds(HeldCheck check, boolean arrived) {
        int limit = settings.timerSeconds();
        return arrived
                ? arrivals.secondsLeft(
                        check.checkId(),
                        OffsetDateTime.parse(check.createdAt()),
                        limit,
                        LOST_SECONDS,
                        OffsetDateTime.now())
                : limit;
    }

    // another server or a restart does not start the delay anew
    private int callDelay(HeldCheck check) {
        long age = Duration.between(OffsetDateTime.parse(check.createdAt()), OffsetDateTime.now())
                .toSeconds();
        return (int) Math.max(0, Math.min(settings.callDelaySeconds(), settings.callDelaySeconds() - age));
    }
}
