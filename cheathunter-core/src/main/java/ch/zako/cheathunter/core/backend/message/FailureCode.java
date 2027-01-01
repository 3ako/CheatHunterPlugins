package ch.zako.cheathunter.core.backend.message;

import jakarta.annotation.Nullable;
import lombok.experimental.UtilityClass;

@UtilityClass
public class FailureCode {
    public boolean pcRecentlyChecked(@Nullable String code) {
        return "check_device_cooldown".equals(code);
    }

    public boolean cancelled(@Nullable String code) {
        return "check_cancelled".equals(code);
    }
}
