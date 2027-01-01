package ch.zako.cheathunter.server.config;

import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record CheckLogSettings(Type type, String serverName, Mysql mysql) {
    public enum Type {
        NONE,
        FILE,
        MYSQL
    }

    @ConfigSerializable
    public record Mysql(String host, int port, String database, String username, String password) {}
}
