package ch.zako.cheathunter.server.platform;

import net.kyori.adventure.text.Component;

public interface Sender {
    boolean hasPermission(String permission);

    void send(Component message);
}
