package ch.zako.cheathunter.velocity;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import java.util.function.BooleanSupplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ProxyCommand {
    ProxyTexts texts;
    BooleanSupplier reload;

    BrigadierCommand build() {
        return new BrigadierCommand(BrigadierCommand.literalArgumentBuilder("chvelocity")
                .requires(source -> source.hasPermission("cheathunter.reload"))
                .executes(context -> send(context, "reload-usage"))
                .then(BrigadierCommand.literalArgumentBuilder("reload").executes(this::reload)));
    }

    private int reload(CommandContext<CommandSource> context) {
        return send(context, reload.getAsBoolean() ? "reloaded" : "reload-failed");
    }

    private int send(CommandContext<CommandSource> context, String text) {
        context.getSource().sendMessage(texts.get(text));
        return Command.SINGLE_SUCCESS;
    }
}
