package ch.zako.cheathunter.server.config;

import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record Place(String world, double x, double y, double z, float yaw, float pitch) {}
