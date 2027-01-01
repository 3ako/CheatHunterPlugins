package ch.zako.cheathunter.server.platform;

import java.util.concurrent.CompletableFuture;

public interface HoldingPlace {
    // false: the player stays where they were, a dead one is taken at the respawn
    CompletableFuture<Boolean> takeAway(ServerPlayer player);

    // false also for a dead player: they go back at the respawn
    boolean canGiveBack(ServerPlayer player);

    void giveBack(ServerPlayer player);

    void forget(ServerPlayer player);
}
