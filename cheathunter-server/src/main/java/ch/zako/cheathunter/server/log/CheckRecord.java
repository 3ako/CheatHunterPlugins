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
        String page) {}
