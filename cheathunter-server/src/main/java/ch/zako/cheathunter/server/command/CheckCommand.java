package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.server.config.Help;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheckCommand {
    Messages messages;
    // null: only other plugins start checks
    @Nullable CheckToggle toggle;

    List<Subcommand> subcommands;

    public void execute(ServerPlayer moderator, String label, List<String> arguments) {
        if (arguments.isEmpty()) {
            sendUsage(moderator, label);
            return;
        }
        Optional<Subcommand> subcommand = find(arguments.get(0));
        if (subcommand.isPresent()) {
            execute(subcommand.get(), moderator, label, arguments.subList(1, arguments.size()));
        } else if (toggle != null && arguments.size() == 1) {
            toggle.toggle(moderator, arguments.get(0), label);
        } else {
            sendUsage(moderator, label);
        }
    }

    private void execute(Subcommand subcommand, ServerPlayer moderator, String label, List<String> arguments) {
        if (!moderator.hasPermission(subcommand.permission())) {
            moderator.send(Messages.fill(messages.forbidden(), "permission", Component.text(subcommand.permission())));
        } else if (!subcommand.execute(moderator, arguments)) {
            moderator.send(usage(subcommand, label));
        }
    }

    public boolean startsChecks() {
        return toggle != null;
    }

    public List<String> complete(Sender sender, List<String> arguments) {
        Stream<String> values = switch (arguments.size()) {
            case 1 -> available(sender).map(Subcommand::name);
            case 2 ->
                find(arguments.get(0)).filter(subcommand -> sender.hasPermission(subcommand.permission())).stream()
                        .flatMap(subcommand -> subcommand.complete().stream());
            default -> Stream.empty();
        };
        String typed = arguments.isEmpty() ? "" : arguments.get(arguments.size() - 1);
        return values.filter(value -> value.regionMatches(true, 0, typed, 0, typed.length()))
                .toList();
    }

    // case-sensitive: a player named "link" is still checked with /<command> LINK
    private Optional<Subcommand> find(String name) {
        return subcommands.stream()
                .filter(subcommand -> subcommand.name().equals(name))
                .findFirst();
    }

    private Stream<Subcommand> available(Sender sender) {
        return subcommands.stream().filter(subcommand -> sender.hasPermission(subcommand.permission()));
    }

    private void sendUsage(ServerPlayer moderator, String label) {
        if (toggle != null) {
            Help help = messages.help();
            moderator.send(help.usage(label, help.check(), help.nick()));
        }
        available(moderator).forEach(subcommand -> moderator.send(usage(subcommand, label)));
    }

    private Component usage(Subcommand subcommand, String label) {
        return subcommand.usage(label + " " + subcommand.name());
    }
}
