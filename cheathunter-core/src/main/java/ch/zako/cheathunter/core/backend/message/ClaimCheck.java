package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;
import java.util.UUID;

public record ClaimCheck(
        UUID checkId, UUID moderatorId, @Nullable String moderatorName) {}
