package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.config.Help;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.List;
import java.util.function.BiFunction;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NickCommand implements Subcommand {
    @Getter
    @Accessors(fluent = true)
    String name;

    Component description;
    Procedure procedure;
    Messages messages;
    // null answer: nothing to say
    BiFunction<String, ServerPlayer, Component> action;

    @Override
    public Component usage(String command) {
        Help help = messages.help();
        return help.usage(command, description, help.nick());
    }

    @Override
    public List<String> complete() {
        return procedure.nicks();
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (arguments.size() != 1) {
            return false;
        }
        Component answer = action.apply(arguments.get(0), moderator);
        if (answer != null) {
            moderator.send(answer);
        }
        return true;
    }
}
