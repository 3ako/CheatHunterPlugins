package ch.zako.cheathunter.core.backend.message;

import com.google.gson.annotations.SerializedName;
import jakarta.annotation.Nullable;
import java.util.UUID;

public record CreatedCheck(
        @SerializedName("checkId") UUID id, @Nullable String code, boolean repeated, String url) {}
