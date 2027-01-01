package ch.zako.cheathunter.api;

import jakarta.annotation.Nullable;
import java.io.Serial;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public class RecentlyCheckedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1;

    private final String nick;
    private final int minutesAgo;
    private final int minutesLeft;
    private final @Nullable String earlierUrl;

    public RecentlyCheckedException(String nick, int minutesAgo, int minutesLeft, @Nullable String earlierUrl) {
        super("%s was checked %d min ago, the same computer can be checked again in %d min: %s"
                .formatted(nick, minutesAgo, minutesLeft, earlierUrl));
        this.nick = nick;
        this.minutesAgo = minutesAgo;
        this.minutesLeft = minutesLeft;
        this.earlierUrl = earlierUrl;
    }
}
