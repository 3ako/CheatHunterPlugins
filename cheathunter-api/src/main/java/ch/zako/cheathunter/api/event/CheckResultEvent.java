package ch.zako.cheathunter.api.event;

import ch.zako.cheathunter.api.PlatformPlayer;
import jakarta.annotation.Nullable;
import java.util.UUID;

public interface CheckResultEvent extends CheckEvent {
    UUID id();

    // null: an automatic check
    @Nullable PlatformPlayer moderator();

    Verdict verdict();

    String url();

    // only with PC_RECENTLY_CHECKED, null: not known
    @Nullable String earlierUrl();

    enum Verdict {
        CLEAN,
        REVIEW,
        BANNED,
        NO_DATA,
        PC_RECENTLY_CHECKED
    }
}
