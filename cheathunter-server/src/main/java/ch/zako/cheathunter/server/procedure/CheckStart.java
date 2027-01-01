package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CheckStart {
    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    CheckedPlayers players;
    PlayerScreen screen;
    ReturnCountdowns returns;
    TimerBars timers;
    ReleaseOutbox outbox;
    HeldChecks heldChecks;
    ModeratorCalls calls;
    Departures departures;
    Moderators moderators;

    void start(
            StartedCheck check, UUID id, String nick, @Nullable ServerPlayer moderator, Release release, boolean held) {
        ServerPlayer player = server.player(id);
        if (!settings.enabled()) {
            if (player != null && check.code() != null) {
                screen.sendCode(player, check.code());
            }
            return;
        }
        // the backend gave out a check that was already over here: it is held anew
        outbox.forget(check.id());
        Checked before = players.get(id);
        boolean sameCheck = before != null && before.id().equals(check.id());
        // the backend repeats no code once a client was there, even if it is lost now
        String code = check.code() == null && sameCheck && before.lost() ? before.code() : check.code();
        // the same or no code: the command was repeated, the timer goes on
        boolean repeated = before != null && (code == null || code.equals(before.code()));
        if (before != null && !repeated) {
            before.closeTimer();
        }
        if (before != null && !sameCheck) {
            heldChecks.endOne(before, ReleaseCheck.RELEASED);
        }

        BasicPlayer asker = moderator == null ? Moderators.AUTOMATIC : Moderators.basic(moderator);
        Checked now = Checked.builder()
                .player(id)
                .id(check.id())
                .page(check.url())
                .nick(nick)
                .moderator(asker)
                .release(release)
                .startedAt(LocalDateTime.now())
                .code(code)
                .issued(code)
                .canCall(settings.callDelaySeconds() <= 0)
                .held(held)
                .build();
        if (before != null) {
            now = now.after(before, moderator == null || moderators.foreign(before, moderator));
        }
        if (sameCheck) {
            now = now.renewing(before);
        }
        now = repeated ? now.goingOn(before) : limited(now);
        players.add(now);
        if (!sameCheck) {
            calls.offerLater(now, settings.callDelaySeconds());
        }
        show(now, asker, player);
    }

    private void show(Checked now, BasicPlayer asker, @Nullable ServerPlayer player) {
        if (now.timer() != null) {
            now.timer().addViewer(asker.id());
            now.timer().show();
        }
        if (now.code() == null) {
            screen.clientStarted(now.player());
        }
        if (player != null) {
            returns.stop(player);
            screen.apply(player);
        } else {
            departures.startedAway(now.player());
        }
    }

    private Checked limited(Checked check) {
        Countdown toStart = TimerBars.countdown(settings.timerSeconds());
        return check.limited(toStart, timers.create(check.player(), check.nick(), messages.timer(), toStart));
    }
}
