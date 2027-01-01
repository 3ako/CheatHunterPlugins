package ch.zako.cheathunter.paper.platform;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class BackgroundTest {
    @Test
    void everyTaskRunsOnTheSameThread() {
        Thread first = thread();
        assertNotSame(Thread.currentThread(), first);
        assertTrue(first.isDaemon());
        assertSame(first, thread());
    }

    private static Thread thread() {
        return CompletableFuture.supplyAsync(Thread::currentThread, Background::run)
                .join();
    }
}
