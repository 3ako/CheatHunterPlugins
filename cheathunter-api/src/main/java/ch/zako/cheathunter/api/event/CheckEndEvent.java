package ch.zako.cheathunter.api.event;

import ch.zako.cheathunter.api.PlatformPlayer;
import jakarta.annotation.Nullable;

public interface CheckEndEvent extends CheckEvent {
    // null: an automatic check
    @Nullable PlatformPlayer moderator();

    Reason reason();

    // only with PC_RECENTLY_CHECKED, null: not known
    @Nullable String earlierUrl();

    enum Reason {
        RELEASED,
        CONFESSED,
        TIMED_OUT,
        NO_MODERATOR,
        LEFT,
        PC_RECENTLY_CHECKED
    }
}
