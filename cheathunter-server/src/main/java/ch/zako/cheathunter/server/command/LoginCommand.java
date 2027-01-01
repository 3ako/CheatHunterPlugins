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

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginCommand implements Subcommand {
    BackendApi api;
    Messages messages;
    Replies replies;

    @Override
    public String name() {
        return "login";
    }

    @Override
    public Component usage(String command) {
        Help help = messages.help();
        return help.usage(command, help.login());
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (!arguments.isEmpty()) {
            return false;
        }
        replies.answer(moderator, api.loginCode(moderator), login -> {
            if (!login.shown()) {
                moderator.send(Messages.fill(messages.loginCode(), "code", Messages.copyable(login.code())));
            }
        });
        return true;
    }
}
