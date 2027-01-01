package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface CheckBackend {
    void cancel(Sender asker, UUID check);

    CompletableFuture<Void> release(UUID check, String reason);

    // the player is on another server of the network now
    CompletableFuture<Boolean> elsewhere(UUID check);

    CompletableFuture<CheckStatus> status(UUID check);

    CompletableFuture<Void> askForModerator(UUID check, String reason);

    // the nick of another moderator who has the player, null: this one has
    CompletableFuture<String> claim(UUID check, ServerPlayer moderator);
}
