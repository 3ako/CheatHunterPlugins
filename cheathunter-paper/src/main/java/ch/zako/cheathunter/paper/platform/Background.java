package ch.zako.cheathunter.paper.platform;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.experimental.UtilityClass;

// Java 21 and newer load the version from src/modern instead
@UtilityClass
public class Background {
    private final ThreadPoolExecutor THREAD =
            new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
                Thread thread = new Thread(task, "CheatHunter background");
                thread.setDaemon(true);
                return thread;
            });

    static {
        // an idle thread would keep the classes of an unloaded plugin
        THREAD.allowCoreThreadTimeOut(true);
    }

    public void run(Runnable task) {
        THREAD.execute(task);
    }
}
