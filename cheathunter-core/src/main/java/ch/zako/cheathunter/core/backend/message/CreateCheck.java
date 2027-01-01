package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;
import java.util.UUID;

public record CreateCheck(
        String playerNick,
        UUID playerUuid,
        @Nullable UUID moderatorId,
        @Nullable Boolean again,
        @Nullable Boolean hold) {}
