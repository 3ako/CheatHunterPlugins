package ch.zako.cheathunter.core.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.http.HttpResponse;
import java.net.http.WebSocketHandshakeException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.LegacyAbstractLogger;

class BackendLinkTest {
    private final List<Long> delays = new ArrayList<>();
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1) {
        @Override
        public void execute(Runnable task) {}

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long delay, long period, TimeUnit unit) {
            return null;
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit) {
            delays.add(unit.toSeconds(delay));
            return null;
        }
    };
    private final List<String> log = new ArrayList<>();
    private final LogList logger = new LogList(log);
    private final BackendLink link = new BackendLink(null, null, logger, timer);
    private int lost;
    private int refused;

    @Test
    void theRetryDelayGrowsUpToAMinuteAndResetsOnceConnected() {
        link.start(message -> {}, () -> lost++, () -> refused++);
        for (int i = 0; i < 6; i++) {
            link.closed("gone", false);
        }
        link.opened(new BackendSocket(link));
        link.closed("gone", false);

        assertEquals(List.of(5L, 10L, 20L, 40L, 60L, 60L, 5L), delays);
        assertEquals(7, lost);
    }

    @Test
    void aShortRestartLeavesNothingInTheLog() {
        connect();
        link.closed("gone", false);
        fail(3);
        connect();

        assertEquals(List.of("INFO Connected to CheatHunter"), log);
    }

    @Test
    void aLongOutageIsLoggedOnce() {
        connect();
        link.closed("gone", false);
        fail(20);
        connect();

        assertEquals(
                List.of(
                        "INFO Connected to CheatHunter",
                        "WARN CheatHunter is unreachable, still trying: {}",
                        "INFO Connected to CheatHunter"),
                log);
    }

    @Test
    void aFailedFirstConnectionIsLoggedAtOnce() {
        fail(1);

        assertEquals(List.of("WARN CheatHunter is unreachable, still trying: {}"), log);
    }

    private void connect() {
        link.start(message -> {}, () -> lost++, () -> refused++);
        link.opened(new BackendSocket(link));
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            link.failed(new IOException("refused"));
        }
    }

    @Test
    void aRevokedKeyIsNotALostConnection() {
        connect();
        link.closed("4401 key", true);
        assertEquals(0, lost);
        assertEquals(1, refused);
        assertEquals(List.of(5L), delays);
    }

    @Test
    void aRejectedKeyIsRefusedAtOnce() {
        connect();
        link.failed(answer(401), 0);
        assertEquals(1, refused);
    }

    @Test
    void onlyTenMinutesOfNothingBut403AreARefusal() {
        connect();
        link.failed(answer(403), minutes(0));
        link.failed(answer(403), minutes(9));
        link.failed(answer(502), minutes(9));
        link.failed(answer(403), minutes(10));
        link.failed(answer(403), minutes(19));
        link.opened(new BackendSocket(link));
        link.failed(answer(403), minutes(20));
        link.failed(answer(403), minutes(29));
        assertEquals(0, refused);
        link.failed(answer(403), minutes(30));
        assertEquals(1, refused);
    }

    private static long minutes(int minutes) {
        return TimeUnit.MINUTES.toNanos(minutes);
    }

    private static Throwable answer(int status) {
        return new WebSocketHandshakeException((HttpResponse<?>) Proxy.newProxyInstance(
                HttpResponse.class.getClassLoader(),
                new Class<?>[] {HttpResponse.class},
                (proxy, method, arguments) -> status));
    }

    @Test
    void aStoppedLinkDoesNotReconnect() {
        link.start(message -> {}, () -> lost++, () -> refused++);
        link.stop();
        link.closed("shutdown", false);

        assertEquals(List.of(), delays);
        assertEquals(0, lost);
    }

    private static class LogList extends LegacyAbstractLogger {
        private final List<String> lines;

        LogList(List<String> lines) {
            this.lines = lines;
        }

        @Override
        protected void handleNormalizedLoggingCall(
                Level level, Marker marker, String message, Object[] arguments, Throwable error) {
            lines.add(level + " " + message);
        }

        @Override
        protected String getFullyQualifiedCallerName() {
            return null;
        }

        @Override
        public boolean isTraceEnabled() {
            return false;
        }

        @Override
        public boolean isDebugEnabled() {
            return false;
        }

        @Override
        public boolean isInfoEnabled() {
            return true;
        }

        @Override
        public boolean isWarnEnabled() {
            return true;
        }

        @Override
        public boolean isErrorEnabled() {
            return true;
        }
    }
}
