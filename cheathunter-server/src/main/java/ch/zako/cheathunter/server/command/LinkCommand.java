package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.config.Help;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LinkCommand implements Subcommand {
    BackendApi api;
    Messages messages;
    Replies replies;

    @Override
    public String name() {
        return "link";
    }

    @Override
    public Component usage(String command) {
        Help help = messages.help();
        return help.usage(command, help.link());
    }

    @Override
    public String permission() {
        return "cheathunter.link";
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (!arguments.isEmpty()) {
            return false;
        }
        replies.answer(moderator, api.addModerator(moderator), member -> {
            if (!member.shown()) {
                moderator.send(
                        member.url() == null
                                ? messages.linked()
                                : messages.link().clickEvent(ClickEvent.openUrl(member.url())));
            }
        });
        return true;
    }
}
