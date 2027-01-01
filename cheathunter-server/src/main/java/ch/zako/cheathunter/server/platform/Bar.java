package ch.zako.cheathunter.server.platform;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;

public interface Bar {
    void update(Component text, BossBar.Color color, double progress);

    void show(ServerPlayer player);

    void hide(ServerPlayer player);

    void close();
}
