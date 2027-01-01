package ch.zako.cheathunter.paper.procedure;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.paper.platform.PaperText;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.Plugin;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheckDialog implements CheckWindow {
    Plugin plugin;
    GameServer server;
    Messages messages;
    String clientPage;
    Component confessButton;

    // null: the server has no dialog API
    @Nullable DialogWindow window;

    public CheckDialog(Plugin plugin, GameServer server, Messages messages, String clientPage, String confessButton) {
        this.plugin = plugin;
        this.server = server;
        this.messages = messages;
        this.clientPage = clientPage;
        this.confessButton = Messages.formatted(confessButton);
        window = window(plugin);
    }

    @Nullable private static DialogWindow window(Plugin plugin) {
        try {
            Class.forName("io.papermc.paper.dialog.Dialog");
        } catch (ClassNotFoundException e) {
            return null;
        }
        try {
            return (DialogWindow) Class.forName("ch.zako.cheathunter.paper.procedure.PaperDialogWindow")
                    .getDeclaredConstructor()
                    .newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getSLF4JLogger().warn("The dialog is not supported on this server version", e);
            return null;
        }
    }

    @Override
    public void show(
            ServerPlayer player,
            String code,
            @Nullable Consumer<ServerPlayer> onCall,
            @Nullable Consumer<ServerPlayer> onConfess,
            Consumer<ServerPlayer> onBack) {
        if (window == null) {
            return;
        }
        window.show(
                ((PaperPlayer) player).player(),
                new DialogWindow.Content(
                        PaperText.json(messages.dialogTitle()),
                        PaperText.json(Messages.fill(messages.dialogText(), "code", Component.text(code))),
                        PaperText.json(messages.dialogCopy()),
                        code,
                        PaperText.json(messages.dialogDownload()),
                        clientPage + "#" + code,
                        PaperText.json(messages.dialogChat()),
                        later(() -> close(player)),
                        onCall == null
                                ? null
                                : button(
                                        messages.dialogCall(),
                                        messages.confirmTitle(),
                                        messages.confirmText(),
                                        messages.confirmYes(),
                                        () -> onCall.accept(player),
                                        () -> onBack.accept(player)),
                        onConfess == null
                                ? null
                                : button(
                                        confessButton,
                                        messages.confessTitle(),
                                        messages.confessText(),
                                        messages.confessYes(),
                                        () -> onConfess.accept(player),
                                        () -> onBack.accept(player))));
    }

    private DialogWindow.ConfirmButton button(
            Component label, Component title, Component text, Component yes, Runnable onYes, Runnable onBack) {
        return new DialogWindow.ConfirmButton(
                PaperText.json(label),
                PaperText.json(title),
                PaperText.json(text),
                PaperText.json(yes),
                later(onYes),
                PaperText.json(messages.confirmBack()),
                later(onBack));
    }

    private Runnable later(Runnable action) {
        return () -> server.run(action);
    }

    @Override
    public void onWalk(Consumer<ServerPlayer> action) {
        if (window != null) {
            window.onWalk(plugin, player -> action.accept(new PaperPlayer(plugin, player)));
        }
    }

    @Override
    public void close(ServerPlayer player) {
        if (window != null) {
            window.close(((PaperPlayer) player).player());
        }
    }
}
