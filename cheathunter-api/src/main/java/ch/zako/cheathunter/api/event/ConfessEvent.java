package ch.zako.cheathunter.api.event;

import ch.zako.cheathunter.api.PlatformPlayer;

public interface ConfessEvent extends CheckEvent {
    PlatformPlayer moderator();
}
