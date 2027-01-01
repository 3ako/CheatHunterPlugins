package ch.zako.cheathunter.api;

import ch.zako.cheathunter.api.event.CheckResultEvent;
import jakarta.annotation.Nullable;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StartedCheck {
    UUID id();

    // null: the player has already connected with it
    @Nullable String code();

    boolean repeated();

    String url();

    CompletableFuture<CheckResultEvent.Verdict> verdict();
}
