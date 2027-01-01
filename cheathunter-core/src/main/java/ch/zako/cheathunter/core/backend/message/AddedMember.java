package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;

// shown: the proxy has given the link to the moderator itself
public record AddedMember(@Nullable String url, boolean shown) {}
