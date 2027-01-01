package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.log.CheckRecord;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CheckJournal {
    EventBus events;
    CheckLog log;

    void confessed(Checked check, BasicPlayer moderator) {
        events.fireConfess(new BasicPlayer(check.player(), check.nick()), moderator);
    }

    void quit(ServerPlayer player) {
        events.fireQuit(Moderators.basic(player));
    }

    void ended(Checked check, BasicPlayer moderator, CheckEndEvent.Reason reason, @Nullable String earlierUrl) {
        events.fireEnd(
                new BasicPlayer(check.player(), check.nick()),
                moderator.equals(Moderators.AUTOMATIC) ? null : moderator,
                reason,
                earlierUrl);
        write(check, reason.name().toLowerCase(Locale.ROOT));
    }

    void write(Checked check, String result) {
        log.add(new CheckRecord(
                check.startedAt(),
                LocalDateTime.now(),
                check.nick(),
                check.player(),
                check.moderator().nick(),
                check.moderator().id(),
                check.clientStarted() || check.lost(),
                result,
                check.page()));
    }
}
