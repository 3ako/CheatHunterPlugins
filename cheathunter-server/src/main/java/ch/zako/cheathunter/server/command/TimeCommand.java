package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.config.Help;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TimeCommand implements Subcommand {
    Procedure procedure;
    Messages messages;

    @Override
    public String name() {
        return "time";
    }

    @Override
    public Component usage(String command) {
        Help help = messages.help();
        return help.usage(command, help.time(), help.nick(), help.minutes());
    }

    @Override
    public List<String> complete() {
        return procedure.nicks();
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (arguments.size() != 2 || !arguments.get(1).matches("[+-]?\\d{1,3}")) {
            return false;
        }
        int seconds = Integer.parseInt(arguments.get(1)) * 60;
        moderator.send(procedure.changeTimer(arguments.get(0), moderator, timer -> timer.add(seconds)));
        return true;
    }
}
