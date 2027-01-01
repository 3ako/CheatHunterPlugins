package ch.zako.cheathunter.server.queue;

import ch.zako.cheathunter.server.platform.ServerPlayer;

public interface QueueMenu {
    void open(ServerPlayer moderator, ModeratorQueue queue);

    // the open ones, and closes those of players who may not see the queue any more
    void refresh(ModeratorQueue queue);

    void closeAll();
}
