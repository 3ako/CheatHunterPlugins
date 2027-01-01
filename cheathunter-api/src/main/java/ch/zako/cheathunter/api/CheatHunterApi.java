package ch.zako.cheathunter.api;

import ch.zako.cheathunter.api.event.CheatHunterEvents;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface CheatHunterApi {
    Optional<PlatformPlayer> player(UUID id);

    Optional<PlatformPlayer> player(String nick);

    CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, PlatformPlayer moderator);

    CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, Release release);

    CheatHunterEvents events();
}
