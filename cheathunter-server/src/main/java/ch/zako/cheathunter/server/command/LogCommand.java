package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.config.LogMessages;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.log.CheckRecord;
import ch.zako.cheathunter.server.log.LoggedCheck;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LogCommand implements Subcommand {
    private static final int LIMIT = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    GameServer server;
    Messages messages;
    CheckLog log;

    @Override
    public String name() {
        return "log";
    }

    @Override
    public Component usage(String command) {
        return messages.help()
                .usage(command, messages.help().log(), messages.help().nick());
    }

    @Override
    public String permission() {
        return "cheathunter.log";
    }

    @Override
    public List<String> complete() {
        return server.players().stream().map(ServerPlayer::nick).toList();
    }

    @Override
    public boolean execute(ServerPlayer moderator, List<String> arguments) {
        if (arguments.size() != 1) {
            return false;
        }
        if (!log.enabled()) {
            moderator.send(messages.log().disabled());
            return true;
        }
        String nick = arguments.get(0);
        log.find(nick, LIMIT)
                .whenCompleteAsync(
                        (checks, error) -> {
                            if (error == null) {
                                show(moderator, nick, checks);
                            } else {
                                server.logger().warn("The check log was not read", error);
                                moderator.send(messages.log().failed());
                            }
                        },
                        server::run);
        return true;
    }

    private void show(ServerPlayer moderator, String nick, List<LoggedCheck> checks) {
        LogMessages texts = messages.log();
        if (checks.isEmpty()) {
            moderator.send(Messages.forPlayer(texts.empty(), nick));
            return;
        }
        moderator.send(Messages.forPlayer(texts.title(), nick));
        checks.forEach(check -> moderator.send(line(check)));
    }

    private Component line(LoggedCheck logged) {
        LogMessages texts = messages.log();
        CheckRecord check = logged.check();
        Component server = logged.server().isEmpty()
                ? Component.empty()
                : Messages.fill(texts.server(), "server", Messages.plain(logged.server()));
        Component text = Messages.forPlayer(texts.check(), check.player());
        text = Messages.fill(text, "time", Component.text(TIME.format(check.startedAt())));
        text = Messages.fill(text, "moderator", Messages.plain(check.moderator()));
        text = Messages.fill(text, "server", server);
        text = Messages.fill(
                text, "result", texts.results().getOrDefault(check.result(), Messages.plain(check.result())));
        return text.clickEvent(ClickEvent.openUrl(check.page()));
    }
}
