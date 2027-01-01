package ch.zako.cheathunter.core.backend.message;

import com.google.gson.JsonObject;
import jakarta.annotation.Nullable;

public record ApiError(
        String code, String message, @Nullable JsonObject params) {}
