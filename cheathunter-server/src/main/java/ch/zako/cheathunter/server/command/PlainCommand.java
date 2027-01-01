package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.List;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PlainCommand implements Subcommand {
    @Getter
    @Accessors(fluent = true)
    String name;

    @Getter
    @Accessors(fluent = true)
    String permission;

    Component description;
    Messages messages;
    Consumer<ServerPlayer> action;

    @Override
    public Component usage(String command) {
        return messages.help().usage(command, description);
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (!arguments.isEmpty()) {
            return false;
        }
        action.accept(moderator);
        return true;
    }
}
