package ch.zako.cheathunter.paper.platform;

import ch.zako.cheathunter.server.platform.Bar;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class PaperBar implements Bar {
    BossBar bar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SOLID);

    @Override
    public void update(Component text, net.kyori.adventure.bossbar.BossBar.Color color, double progress) {
        bar.setTitle(PaperText.legacy(text));
        bar.setColor(BarColor.valueOf(color.name()));
        bar.setProgress(progress);
    }

    @Override
    public void show(ServerPlayer player) {
        bar.addPlayer(((PaperPlayer) player).player());
    }

    @Override
    public void hide(ServerPlayer player) {
        bar.removePlayer(((PaperPlayer) player).player());
    }

    @Override
    public void close() {
        bar.removeAll();
    }
}
