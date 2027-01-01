package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.config.YamlFiles;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.minimessage.MiniMessage;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ProxyCommand {
    Path directory;
    Supplier<String> language;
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

    @SneakyThrows(IOException.class)
    private int send(CommandContext<CommandSource> context, String text) {
        String file = "en".equals(language.get()) ? "lang/en.yml" : "lang/ru.yml";
        String message = YamlFiles.read(directory, file).node(text).getString("");
        context.getSource().sendMessage(MiniMessage.miniMessage().deserialize(message));
        return Command.SINGLE_SUCCESS;
    }
}
