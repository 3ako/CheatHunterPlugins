package ch.zako.cheathunter.server.queue;

import ch.zako.cheathunter.core.hold.HeldCheck.Attention;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.QueueMessages;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class QueueTexts {
    Messages messages;

    public Component title() {
        return messages.queue().title();
    }

    public Component name(Waiting waiting) {
        return Messages.forPlayer(messages.queue().player(), waiting.playerNick());
    }

    public long minutes(Waiting waiting) {
        return Math.max(
                0,
                Duration.between(OffsetDateTime.parse(waiting.since()), OffsetDateTime.now())
                        .toMinutes());
    }

    public List<Component> lines(Waiting waiting, long minutes) {
        QueueMessages texts = messages.queue();
        Component place = waiting.server() == null ? texts.unknownServer() : Messages.plain(waiting.server());
        Component state = waiting.claim() == null
                ? Messages.fill(texts.waits(), "time", messages.duration((int) minutes))
                : Messages.fill(
                        texts.taken(),
                        "moderator",
                        Messages.plain(waiting.claim().moderatorName()));
        return List.of(
                Messages.fill(texts.server(), "server", place),
                Messages.fill(texts.reason(), "reason", reason(waiting.reason())),
                state,
                Component.empty(),
                texts.keyTake(),
                texts.keyLink(),
                Messages.fill(texts.keyRelease(), "key", Component.keybind("key.drop")));
    }

    private Component reason(String reason) {
        return switch (reason) {
            case Attention.CANT_DOWNLOAD -> messages.queue().cantDownload();
            case Attention.BROKE_OFF -> messages.queue().brokeOff();
            case Attention.TIMED_OUT -> messages.queue().timedOut();
            default -> Messages.plain(reason);
        };
    }
}
