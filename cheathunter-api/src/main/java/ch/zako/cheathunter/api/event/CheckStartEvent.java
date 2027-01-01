package ch.zako.cheathunter.api.event;

import ch.zako.cheathunter.api.PlatformPlayer;
import jakarta.annotation.Nullable;

public interface CheckStartEvent extends CheckEvent {
    // null: an automatic check
    @Nullable PlatformPlayer moderator();

    boolean cancelled();

    void cancel();
}
