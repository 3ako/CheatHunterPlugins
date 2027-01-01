package ch.zako.cheathunter.core.backend.message;

import java.util.UUID;

public record AttentionCheck(UUID checkId, String reason) {}
