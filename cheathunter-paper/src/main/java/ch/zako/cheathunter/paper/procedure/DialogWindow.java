package ch.zako.cheathunter.paper.procedure;

import jakarta.annotation.Nullable;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

// texts are JSON: the plugin and the server have different Adventure classes
public interface DialogWindow {
    void show(Player player, Content content);

    void close(Player player);

    void onWalk(Plugin plugin, Consumer<Player> action);

    record Content(
            String title,
            String text,
            String copyLabel,
            String code,
            String pageLabel,
            String page,
            String chatLabel,
            Runnable onChat,
            // null: no button
            @Nullable ConfirmButton call,
            // null: no button
            @Nullable ConfirmButton confess) {}

    record ConfirmButton(
            String label,
            String title,
            String text,
            String yesLabel,
            Runnable onYes,
            String backLabel,
            Runnable onBack) {}
}
