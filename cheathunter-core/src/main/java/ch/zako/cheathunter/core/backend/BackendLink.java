package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.core.config.BackendSettings;
import jakarta.annotation.Nullable;
import java.net.http.HttpClient;
import java.net.http.WebSocketHandshakeException;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BackendLink {
    private static final int PING_SECONDS = 5;
    private static final int MIN_RETRY = 5;
    private static final int MAX_RETRY = 60;
    // a 403 does not always mean a refused key
    private static final long FORBIDDEN_NANOS = TimeUnit.MINUTES.toNanos(10);

    HttpClient http;
    BackendSettings settings;
    Logger logger;
    ScheduledExecutorService timer;
    String proxyId = UUID.randomUUID().toString();

    @NonFinal
    Consumer<String> onMessage;

    @NonFinal
    Runnable onLost;

    @NonFinal
    Runnable onRefused;

    @NonFinal
    @Nullable volatile BackendSocket socket;

    @NonFinal
    int retry = MIN_RETRY;

    // null: the last answer was not 403
    @NonFinal
    @Nullable Long forbiddenSince;

    @NonFinal
    boolean everConnected;

    @NonFinal
    boolean reported;

    public void start(Consumer<String> onMessage, Runnable onLost, Runnable onRefused) {
        this.onMessage = onMessage;
        this.onLost = onLost;
        this.onRefused = onRefused;
        timer.execute(this::connect);
        timer.scheduleAtFixedRate(this::ping, PING_SECONDS, PING_SECONDS, TimeUnit.SECONDS);
    }

    public void stop() {
        timer.shutdownNow();
        BackendSocket current = socket;
        if (current != null) {
            current.close("shutdown");
        }
    }

    public void send(String message) {
        BackendSocket current = socket;
        if (current != null) {
            current.send(message);
        }
    }

    void opened(BackendSocket opened) {
        socket = opened;
        // stop() came during the handshake and saw no socket
        if (timer.isShutdown()) {
            opened.close("shutdown");
            return;
        }
        retry = MIN_RETRY;
        forbiddenSince = null;
        if (!everConnected || reported) {
            logger.info("Connected to CheatHunter");
        }
        everConnected = true;
        reported = false;
    }

    void received(String message) {
        onMessage.accept(message);
    }

    void closed(String reason, boolean refused) {
        socket = null;
        // a stopped plugin has nobody to tell
        if (!timer.isShutdown()) {
            (refused ? onRefused : onLost).run();
        }
        logger.debug("Disconnected from CheatHunter: {}", reason);
        reconnect();
    }

    // a restart of the backend is over before the delay reaches its maximum and leaves nothing in the log
    void failed(Throwable error) {
        failed(error, System.nanoTime());
    }

    void failed(Throwable error, long now) {
        int status = status(error);
        boolean rejected = status == 401;
        if (status != 403) {
            forbiddenSince = null;
        } else if (forbiddenSince == null) {
            forbiddenSince = now;
        }
        boolean forbidden = forbiddenSince != null && now - forbiddenSince >= FORBIDDEN_NANOS;
        // the key may have been revoked while there was no connection
        if ((rejected || forbidden) && !timer.isShutdown()) {
            onRefused.run();
        }
        if (!reported && !timer.isShutdown() && (rejected || !everConnected || retry == MAX_RETRY)) {
            reported = true;
            logger.warn("CheatHunter is unreachable, still trying: {}", reason(error));
        }
        reconnect();
    }

    private void connect() {
        http.newWebSocketBuilder()
                .connectTimeout(BackendHttp.TIMEOUT)
                .header("Authorization", "Bearer " + settings.key())
                .header("X-Proxy-Id", proxyId)
                .buildAsync(settings.socket(), new BackendSocket(this))
                .whenComplete((opened, error) -> {
                    if (error != null) {
                        failed(error);
                    }
                });
    }

    private void reconnect() {
        if (timer.isShutdown()) {
            return;
        }
        timer.schedule(this::connect, retry, TimeUnit.SECONDS);
        retry = Math.min(retry * 2, MAX_RETRY);
    }

    private void ping() {
        BackendSocket current = socket;
        if (current != null) {
            current.ping();
        }
    }

    private static String reason(Throwable error) {
        int status = status(error);
        if (status == 0) {
            return cause(error).toString();
        }
        return status == 401 ? "the server key was rejected" : "HTTP " + status;
    }

    private static int status(Throwable error) {
        return cause(error) instanceof WebSocketHandshakeException handshake
                ? handshake.getResponse().statusCode()
                : 0;
    }

    private static Throwable cause(Throwable error) {
        return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
    }
}
