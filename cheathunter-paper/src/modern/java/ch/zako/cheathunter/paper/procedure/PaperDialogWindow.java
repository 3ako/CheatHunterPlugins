package ch.zako.cheathunter.paper.procedure;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.plugin.Plugin;

public class PaperDialogWindow implements DialogWindow {
    @Override
    public void show(Player player, Content content) {
        List<ActionButton> buttons = new ArrayList<>(List.of(
                button(content.pageLabel(), DialogAction.staticAction(ClickEvent.openUrl(content.page()))),
                button(content.copyLabel(), DialogAction.staticAction(ClickEvent.copyToClipboard(content.code())))));
        if (content.call() != null) {
            buttons.add(button(content.call()));
        }
        if (content.confess() != null) {
            buttons.add(button(content.confess()));
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(base(content.title(), content.text()))
                .type(DialogType.multiAction(buttons)
                        .columns(2)
                        .exitAction(button(content.chatLabel(), once(content.onChat())))
                        .build())));
    }

    // Esc runs the second button
    private static Dialog confirm(ConfirmButton confirm) {
        return Dialog.create(factory -> factory.empty()
                .base(base(confirm.title(), confirm.text()))
                .type(DialogType.confirmation(
                        button(confirm.yesLabel(), once(confirm.onYes())),
                        button(confirm.backLabel(), once(confirm.onBack())))));
    }

    private static DialogBase base(String title, String text) {
        return DialogBase.builder(text(title))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .body(List.of(DialogBody.plainMessage(text(text), 300)))
                .build();
    }

    @Override
    public void close(Player player) {
        player.closeDialog();
    }

    // keys, not positions: falling, water and mobs also move a player
    @Override
    public void onWalk(Plugin plugin, Consumer<Player> action) {
        Bukkit.getPluginManager()
                .registerEvent(
                        PlayerInputEvent.class,
                        new Listener() {},
                        EventPriority.MONITOR,
                        (listener, event) -> {
                            PlayerInputEvent pressed = (PlayerInputEvent) event;
                            if (walks(pressed.getInput())) {
                                action.accept(pressed.getPlayer());
                            }
                        },
                        plugin);
    }

    private static boolean walks(Input input) {
        return input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump();
    }

    private static ActionButton button(ConfirmButton button) {
        return button(button.label(), DialogAction.staticAction(ClickEvent.showDialog(confirm(button))));
    }

    private static ActionButton button(String label, DialogAction action) {
        return ActionButton.builder(text(label)).action(action).build();
    }

    private static DialogAction once(Runnable action) {
        return DialogAction.customClick(
                (response, audience) -> action.run(),
                ClickCallback.Options.builder().uses(1).build());
    }

    private static Component text(String json) {
        return GsonComponentSerializer.gson().deserialize(json);
    }
}
