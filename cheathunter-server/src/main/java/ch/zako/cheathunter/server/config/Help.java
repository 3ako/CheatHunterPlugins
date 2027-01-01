package ch.zako.cheathunter.server.config;

import net.kyori.adventure.text.Component;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record Help(
        Component line,
        Component nick,
        Component minutes,
        Component check,
        Component confess,
        Component pause,
        Component time,
        Component again,
        Component take,
        Component queue,
        Component log,
        Component link,
        Component login,
        Component reload) {
    public Component usage(String command, Component description, Component... arguments) {
        Component full = Component.text(command);
        for (Component argument : arguments) {
            full = full.append(Component.space()).append(argument);
        }
        return Messages.fill(Messages.fill(line, "command", full), "description", description);
    }
}
