package ch.zako.cheathunter.server.config;

import net.kyori.adventure.text.Component;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record QueueMessages(
        Component bar,
        Component title,
        Component unavailable,
        Component empty,
        Component player,
        Component server,
        Component unknownServer,
        Component reason,
        Component cantDownload,
        Component brokeOff,
        Component timedOut,
        Component waits,
        Component taken,
        Component keyTake,
        Component keyLink,
        Component keyRelease,
        Component noPlace,
        Component notMoved) {}
