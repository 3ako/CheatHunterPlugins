package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.api.RecentlyCheckedException;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.Sender;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Replies {
    GameServer server;
    Messages messages;
    String command;

    <T> void answer(Sender receiver, CompletableFuture<T> reply, Consumer<T> onSuccess) {
        reply.whenCompleteAsync(
                (result, error) -> {
                    if (error == null) {
                        onSuccess.accept(result);
                        return;
                    }
                    if (error.getCause() instanceof RecentlyCheckedException recent) {
                        receiver.send(recent(recent));
                    } else {
                        receiver.send(
                                error.getCause() instanceof BackendApi.RefusedException refused
                                        ? refusal(refused)
                                        : messages.unavailable());
                    }
                },
                server::run);
    }

    private Component recent(RecentlyCheckedException recent) {
        Component text = Messages.forPlayer(messages.recentlyChecked(), recent.nick());
        text = Messages.fill(text, "ago", messages.duration(recent.minutesAgo()));
        text = Messages.fill(text, "left", messages.duration(recent.minutesLeft()));
        // suggested, not run: a click on an old line would start a new check
        Component again =
                messages.checkAgain().clickEvent(ClickEvent.suggestCommand("/" + command + " again " + recent.nick()));
        Component buttons = recent.earlierUrl() == null
                ? again
                : Component.textOfChildren(messages.earlierPage(recent.earlierUrl()), Component.text("   "), again);
        return Component.textOfChildren(text, Component.newline(), buttons);
    }

    private Component refusal(BackendApi.RefusedException refused) {
        return switch (Objects.requireNonNullElse(refused.code(), "")) {
            case "server_member_not_found", "server_member_not_linked" -> {
                String link = "/" + command + " link";
                yield Messages.fill(messages.notLinked(), "command", Component.text(link))
                        .clickEvent(ClickEvent.runCommand(link));
            }
            case "server_role_forbidden" -> messages.keyRights();
            default -> Messages.fill(messages.refused(), "reason", Component.text(refused.getMessage()));
        };
    }
}
