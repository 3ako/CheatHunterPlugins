package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class OutcomeCommands {
    GameServer server;
    Messages messages;
    Moderators moderators;

    void run(UUID check, String nick, BasicPlayer moderator, List<String> commands) {
        for (String template : commands) {
            String command = template.replace("<player>", nick)
                    .replace("<moderator>", CommandNick.safe(moderator.nick()) ? moderator.nick() : "?")
                    .replace("<check>", check.toString());
            boolean done = false;
            try {
                done = server.runConsoleCommand(command);
            } catch (RuntimeException e) {
                server.logger().error("The command failed: {}", command, e);
            }
            if (!done) {
                server.logger().warn("The command did not work: {}", command);
                moderators.tell(Messages.fill(messages.commandFailed(), "command", Component.text(command)));
            }
        }
    }
}
