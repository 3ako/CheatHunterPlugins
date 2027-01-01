package ch.zako.cheathunter.server.log;

import java.time.LocalDateTime;
import java.util.UUID;

public record CheckRecord(
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        String player,
        UUID playerId,
        String moderator,
        UUID moderatorId,
        boolean clientStarted,
        String result,
        String page) {
    // VARCHAR(255) in MySQL
    private static final int MAX_PAGE = 255;

    public CheckRecord {
        page = page.substring(0, Math.min(page.length(), MAX_PAGE));
    }
}
