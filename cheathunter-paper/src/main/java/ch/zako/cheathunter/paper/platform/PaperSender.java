package ch.zako.cheathunter.paper.platform;

import ch.zako.cheathunter.server.platform.Sender;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

public record PaperSender(CommandSender sender) implements Sender {
    @Override
    public boolean hasPermission(String permission) {
        return sender.hasPermission(permission);
    }

    @Override
    public void send(Component message) {
        PaperText.send(sender, message);
    }
}
