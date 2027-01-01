package ch.zako.cheathunter.paper.platform;

import lombok.experimental.UtilityClass;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.json.JSONOptions;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.chat.ComponentSerializer;
import org.bukkit.command.CommandSender;

// through JSON: the plugin carries its own Adventure, the server knows a different one
@UtilityClass
public class PaperText {
    // 1.16.5 reads clickEvent, 1.21.5+ reads click_event
    private final GsonComponentSerializer JSON = GsonComponentSerializer.builder()
            .options(JSONOptions.compatibility())
            .build();

    public void send(CommandSender receiver, Component message) {
        receiver.spigot().sendMessage(bungee(message));
    }

    public String legacy(Component message) {
        return BaseComponent.toLegacyText(bungee(message));
    }

    public String json(Component message) {
        return JSON.serialize(message);
    }

    public BaseComponent[] bungee(Component message) {
        return ComponentSerializer.parse(json(message));
    }
}
