package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;

// shown: the proxy has given the code to the moderator itself
public record LoginCode(@Nullable String code, boolean shown) {}
