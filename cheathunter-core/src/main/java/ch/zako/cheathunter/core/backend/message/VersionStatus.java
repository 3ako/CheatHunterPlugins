package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;

// update: a newer version, null when there is none
public record VersionStatus(boolean supported, @Nullable String update) {}
