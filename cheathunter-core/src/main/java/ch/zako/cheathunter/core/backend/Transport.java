package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import jakarta.annotation.Nullable;
import java.util.concurrent.CompletableFuture;

public interface Transport {
    // no asker: the request names no player
    CompletableFuture<Reply> call(@Nullable PlatformPlayer asker, Action action, String body);
}
