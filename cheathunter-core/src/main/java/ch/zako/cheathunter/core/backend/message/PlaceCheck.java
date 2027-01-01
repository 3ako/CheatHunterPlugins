package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;
import java.util.UUID;

// server null: not in the game
public record PlaceCheck(UUID checkId, @Nullable String server) {}
