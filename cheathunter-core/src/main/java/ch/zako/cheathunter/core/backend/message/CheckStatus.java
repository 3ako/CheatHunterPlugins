package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;
import java.util.Set;

public record CheckStatus(
        String status,
        boolean open,
        @Nullable String connectedAt,
        @Nullable String failureCode,
        @Nullable String verdict,
        @Nullable Boolean rechecking,
        @Nullable String earlierUrl) {
    // the player can go on with the same code
    private static final Set<String> RETRIED = Set.of("check_no_game", "check_collect_failed");

    public boolean clientStarted() {
        return connectedAt != null;
    }

    public boolean pcRecentlyChecked() {
        return FailureCode.pcRecentlyChecked(failureCode);
    }

    public boolean cancelled() {
        return FailureCode.cancelled(failureCode);
    }

    public boolean uploaded() {
        return status.equals("submitted") || status.equals("archived");
    }

    public boolean judged() {
        return verdict != null && !Boolean.TRUE.equals(rechecking);
    }

    public boolean endedWithoutData() {
        return !uploaded() && !open && (failureCode == null || !RETRIED.contains(failureCode));
    }
}
