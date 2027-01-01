package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.List;
import net.kyori.adventure.text.Component;

public interface Subcommand {
    String name();

    Component usage(String command);

    default String permission() {
        return Procedure.PERMISSION;
    }

    default List<String> complete() {
        return List.of();
    }

    // false: wrong arguments, the usage is shown
    boolean execute(ServerPlayer moderator, List<String> arguments);
}
