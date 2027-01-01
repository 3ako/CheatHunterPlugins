package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.hold.HeldCheck;
import jakarta.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.With;

@With(AccessLevel.PRIVATE)
@Builder
record Checked(
        UUID player,
        UUID id,
        String page,
        String nick,
        BasicPlayer moderator,
        Release release,
        LocalDateTime startedAt,
        // null: nothing to wait for, the client is running or the check broke off
        @Nullable String code,
        // the last one shown to the player
        @Nullable String issued,
        boolean clientStarted,
        // the player has had the time to try the download
        boolean canCall,
        // the player asked for a moderator, the code still works
        boolean called,
        // the backend holds the player until it hears of the end
        boolean held,
        // null: the backend has not named this check in a list
        @Nullable HeldCheck.Client client,
        // null: no limit. Stands while the client is running
        @Nullable Countdown toStart,
        @Nullable TimerBar timer,
        // null: no moderator has come yet
        @Nullable HeldCheck.Claim claim) {
    boolean lost() {
        return client == HeldCheck.Client.LOST;
    }

    boolean waitsForClient() {
        return code != null && !called;
    }

    boolean waitsForModerator() {
        return needsModerator() && timer != null;
    }

    boolean needsModerator() {
        return (called || code == null) && !clientStarted;
    }

    // not once CheatHunter has run: a confession must not be a way out of what it finds
    boolean mayConfess() {
        return waitsForClient() && !lost() && claim == null;
    }

    Checked started() {
        return withCode(null).withClientStarted(true).withCalled(false);
    }

    Checked brokenOff() {
        return withCode(null).withClientStarted(false).withCalled(false);
    }

    Checked codeGone() {
        return withCode(null);
    }

    // a lost client may be started again
    Checked codeAgain(String again, @Nullable Countdown left, @Nullable TimerBar bar) {
        return withCode(again)
                .withIssued(again)
                .withClientStarted(false)
                .withCalled(false)
                .limited(left, bar);
    }

    Checked limited(@Nullable Countdown left, @Nullable TimerBar bar) {
        return withToStart(left).withTimer(bar);
    }

    Checked offeredCall() {
        return withCanCall(true);
    }

    Checked calledModerator() {
        return withCalled(true);
    }

    Checked waitingWith(@Nullable TimerBar bar) {
        return withTimer(bar);
    }

    Checked takenBy(BasicPlayer owner) {
        return withModerator(owner).withTimer(null);
    }

    Checked claimedBy(BasicPlayer owner, HeldCheck.Claim by) {
        return takenBy(owner).withClaim(by);
    }

    Checked unclaimed(BasicPlayer owner) {
        return withModerator(owner).withClaim(null);
    }

    Checked clientNow(HeldCheck.Client now) {
        return withClient(now);
    }

    // a new code does not free the player: it is still the same check for the log
    Checked after(Checked before, boolean keepsOwner) {
        return withStartedAt(before.startedAt).withModerator(keepsOwner ? before.moderator : moderator);
    }

    // the backend gave out the check that is already here
    Checked renewing(Checked before) {
        return withIssued(code == null ? before.issued : code)
                .withCanCall(before.canCall)
                .withHeld(held || before.held)
                .withClient(before.client)
                .withClaim(before.claim);
    }

    // the timer goes on
    Checked goingOn(Checked before) {
        return withClientStarted(before.clientStarted).withCalled(before.called).limited(before.toStart, before.timer);
    }

    void showTimer() {
        if (timer != null) {
            timer.addViewer(moderator.id());
            timer.show();
        }
    }

    void closeTimer() {
        if (timer != null) {
            timer.close();
        }
    }
}
