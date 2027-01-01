package ch.zako.cheathunter.paper.command;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.List;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CallCommand extends Command {
    Plugin plugin;
    Procedure procedure;

    public CallCommand(Plugin plugin, Procedure procedure) {
        super(Procedure.CALL_COMMAND);
        this.plugin = plugin;
        this.procedure = procedure;
    }

    // until the check ends: a newer client asks to confirm a click on a command it does not know
    @Override
    public boolean testPermissionSilent(CommandSender sender) {
        return sender instanceof Player player && procedure.checks(player.getUniqueId());
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] arguments) {
        if (sender instanceof Player player) {
            procedure.callModerator(new PaperPlayer(plugin, player));
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] arguments) {
        return List.of();
    }
}
