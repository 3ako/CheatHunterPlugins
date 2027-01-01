package ch.zako.cheathunter.server.config;

import java.util.Map;
import net.kyori.adventure.text.Component;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record LogMessages(
        Component disabled,
        Component failed,
        Component empty,
        Component title,
        Component check,
        Component server,
        Map<String, Component> results) {}
