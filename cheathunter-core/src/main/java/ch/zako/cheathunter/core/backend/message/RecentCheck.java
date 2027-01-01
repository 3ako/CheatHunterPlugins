package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;

// params of check_player_recent, in minutes
public record RecentCheck(int ago, int minutes, @Nullable String page) {}
