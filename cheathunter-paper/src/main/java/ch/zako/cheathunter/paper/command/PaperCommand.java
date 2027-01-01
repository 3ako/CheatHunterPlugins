package ch.zako.cheathunter.paper.command;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.paper.platform.PaperSender;
import ch.zako.cheathunter.paper.platform.PaperText;
import ch.zako.cheathunter.server.command.CheckCommand;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaperCommand extends Command {
    static final String RELOAD = "reload";

    Plugin plugin;
    Messages messages;
    CheckCommand command;
    Consumer<Sender> reload;

    public PaperCommand(String name, Plugin plugin, Messages messages, CheckCommand command, Consumer<Sender> reload) {
        super(name);
        setPermission(Procedure.PERMISSION);
        this.plugin = plugin;
        this.messages = messages;
        this.command = command;
        this.reload = reload;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] arguments) {
        if (!testPermissionSilent(sender)) {
            PaperText.send(
                    sender, Messages.fill(messages.forbidden(), "permission", Component.text(Procedure.PERMISSION)));
            return true;
        }
        if (sender instanceof Player moderator) {
            command.execute(new PaperPlayer(plugin, moderator), label, List.of(arguments));
        } else if (List.of(arguments).equals(List.of(RELOAD))) {
            reload.accept(new PaperSender(sender));
        } else {
            PaperText.send(sender, messages.onlyPlayer());
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] arguments) {
        if (!testPermissionSilent(sender)) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        if (command.startsChecks() && arguments.length == 1) {
            values.addAll(super.tabComplete(sender, alias, arguments));
        }
        values.addAll(command.complete(new PaperSender(sender), List.of(arguments)));
        return values;
    }
}
