package ch.zako.cheathunter.core.backend;

import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
class BackendSocket implements WebSocket.Listener {
    private static final long SILENCE_NANOS = TimeUnit.SECONDS.toNanos(20);
    // the list of held checks of a whole network
    private static final int MAX_MESSAGE = 256 * 1024;
    // the key was revoked, the server lost its access
    private static final Set<Integer> REFUSED = Set.of(4401, 4403);

    final BackendLink link;
    final StringBuilder text = new StringBuilder();
    final ReentrantLock lock = new ReentrantLock();
    final AtomicBoolean closed = new AtomicBoolean();
    WebSocket socket;
    volatile long seenAt = System.nanoTime();
    CompletableFuture<?> sending = CompletableFuture.completedFuture(null);

    @Override
    public void onOpen(WebSocket socket) {
        this.socket = socket;
        link.opened(this);
        socket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
        seenAt = System.nanoTime();
        if (text.length() + data.length() > MAX_MESSAGE) {
            close("message too large");
            return null;
        }
        text.append(data);
        if (last) {
            String message = text.toString();
            text.setLength(0);
            link.received(message);
        }
        socket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onPong(WebSocket socket, ByteBuffer message) {
        seenAt = System.nanoTime();
        socket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
        close(code + " " + reason, REFUSED.contains(code));
        return null;
    }

    @Override
    public void onError(WebSocket socket, Throwable error) {
        close(error.toString());
    }

    void send(String message) {
        enqueue(() -> socket.sendText(message, true));
    }

    void ping() {
        if (System.nanoTime() - seenAt > SILENCE_NANOS) {
            close("no answer");
            return;
        }
        enqueue(() -> socket.sendPing(ByteBuffer.allocate(0)));
    }

    void close(String reason) {
        close(reason, false);
    }

    private void close(String reason, boolean refused) {
        if (closed.getAndSet(true)) {
            return;
        }
        socket.abort();
        link.closed(reason, refused);
    }

    // the JDK socket refuses a send while the previous one is still going out
    private void enqueue(Supplier<CompletableFuture<WebSocket>> next) {
        lock.lock();
        try {
            sending = sending.handle((done, error) -> null).thenCompose(done -> next.get());
        } finally {
            lock.unlock();
        }
    }
}
