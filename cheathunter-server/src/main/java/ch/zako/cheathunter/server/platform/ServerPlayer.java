package ch.zako.cheathunter.server.platform;

import ch.zako.cheathunter.core.check.OnlinePlayer;
import net.kyori.adventure.text.Component;

public interface ServerPlayer extends OnlinePlayer, Sender {
    void title(Component title, Component subtitle);

    // until the next one in a second, without fading
    void countdownTitle(Component title, Component subtitle);

    void clearTitle();

    // the ones the player may use have changed
    void updateCommands();

    void leaveVehicleAndInventory();

    void teleport(ServerPlayer target);
}
