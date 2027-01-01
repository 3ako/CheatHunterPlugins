package ch.zako.cheathunter.server.procedure;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;

@Getter(AccessLevel.PACKAGE)
@Accessors(fluent = true)
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Countdown {
    private static final int LAST_SECONDS = 10;

    int total;
    int left;
    boolean paused;
    boolean resumed;

    Countdown(int seconds) {
        total = seconds;
        left = seconds;
    }

    boolean tick() {
        if (paused || left == 0) {
            return false;
        }
        left--;
        return left == 0;
    }

    public void add(int seconds) {
        // at zero it would not run out any more
        left = Math.max(Math.min(left, 1), left + seconds);
        total = Math.max(total, left);
    }

    // the least time is given once, or breaking off again and again would add it up
    void resume(int least) {
        left = Math.max(left, resumed ? Math.min(least, LAST_SECONDS) : least);
        total = Math.max(total, left);
        resumed = true;
    }

    public void togglePause() {
        paused = !paused;
    }
}
