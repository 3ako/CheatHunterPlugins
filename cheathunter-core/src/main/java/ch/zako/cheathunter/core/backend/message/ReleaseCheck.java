package ch.zako.cheathunter.core.backend.message;

import java.util.UUID;

public record ReleaseCheck(UUID checkId, String reason) {
    public static final String RELEASED = "released";
}
