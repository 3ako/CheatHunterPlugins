package ch.zako.cheathunter.paper.command;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.command.CheckCommand;
import ch.zako.cheathunter.server.command.CheckToggle;
import ch.zako.cheathunter.server.command.LinkCommand;
import ch.zako.cheathunter.server.command.LogCommand;
import ch.zako.cheathunter.server.command.LoginCommand;
import ch.zako.cheathunter.server.command.NickCommand;
import ch.zako.cheathunter.server.command.PlainCommand;
import ch.zako.cheathunter.server.command.Replies;
import ch.zako.cheathunter.server.command.Subcommand;
import ch.zako.cheathunter.server.command.TimeCommand;
import ch.zako.cheathunter.server.config.Help;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.Settings;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.procedure.Countdown;
import ch.zako.cheathunter.server.procedure.Procedure;
import ch.zako.cheathunter.server.queue.ModeratorQueue;
import jakarta.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaperCommands {
    private static final String COMMAND_PREFIX = "cheathunter";

    Plugin plugin;
    GameServer server;
    BackendApi api;
    Consumer<Sender> reload;
    List<Command> commands = new ArrayList<>();

    public void register(
            Settings settings,
            Messages messages,
            Replies replies,
            CheckLog checkLog,
            Procedure procedure,
            @Nullable CheckToggle toggle,
            @Nullable ModeratorQueue queue) {
        List<Subcommand> subcommands = new ArrayList<>();
        if (toggle != null) {
            subcommands.addAll(procedureCommands(messages, checkLog, procedure, toggle, queue));
        }
        subcommands.add(new LinkCommand(api, messages, replies));
        subcommands.add(new LoginCommand(api, messages, replies));
        subcommands.add(new PlainCommand(
                PaperCommand.RELOAD, "cheathunter.reload", messages.help().reload(), messages, reload::accept));
        CheckCommand check = new CheckCommand(messages, toggle, subcommands);
        CommandMap map = plugin.getServer().getCommandMap();
        for (String name : settings.commands()) {
            PaperCommand command = new PaperCommand(name, plugin, messages, check, reload);
            map.register(COMMAND_PREFIX, command);
            commands.add(command);
        }
        if (toggle != null && procedure.enabled()) {
            CallCommand call = new CallCommand(plugin, procedure);
            map.register(COMMAND_PREFIX, call);
            commands.add(call);
        }
        // after every plugin is on: a later one may take the name
        server.run(() -> commands.stream()
                .filter(command -> command instanceof PaperCommand)
                .filter(command -> map.getCommand(command.getName()) != command)
                .forEach(command -> plugin.getSLF4JLogger()
                        .warn(
                                "Command /{} belongs to another plugin, change commands in config.yml",
                                command.getName())));
    }

    private List<Subcommand> procedureCommands(
            Messages messages,
            CheckLog checkLog,
            Procedure procedure,
            CheckToggle toggle,
            @Nullable ModeratorQueue queue) {
        List<Subcommand> subcommands = new ArrayList<>();
        Help help = messages.help();
        subcommands.add(new NickCommand("confess", help.confess(), procedure, messages, procedure::confess));
        subcommands.add(new NickCommand(
                "pause",
                help.pause(),
                procedure,
                messages,
                (nick, moderator) -> procedure.changeTimer(nick, moderator, Countdown::togglePause)));
        subcommands.add(new TimeCommand(procedure, messages));
        subcommands.add(new NickCommand("again", help.again(), procedure, messages, toggle::again));
        subcommands.add(new NickCommand("take", help.take(), procedure, messages, procedure::take));
        subcommands.add(new LogCommand(server, messages, checkLog));
        if (queue != null) {
            subcommands.add(new PlainCommand("queue", Procedure.PERMISSION, help.queue(), messages, queue::open));
        }
        return subcommands;
    }

    public void unregister() {
        // a command left in the map would call the unloaded plugin and keep its name taken
        Map<String, Command> known = plugin.getServer().getCommandMap().getKnownCommands();
        // by name: newer Paper versions list the names with the prefix without it
        for (Command command : commands) {
            for (String name : List.of(command.getName(), COMMAND_PREFIX + ":" + command.getName())) {
                if (known.get(name) == command) {
                    known.remove(name);
                }
            }
        }
        commands.clear();
    }
}
