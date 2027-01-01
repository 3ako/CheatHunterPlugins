package ch.zako.cheathunter.core.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.config.BackendSettings;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class BackendHttpTest {
    private HttpServer server;

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void acceptsAnswerUpToTheLimit() throws Exception {
        String body = "a".repeat(LimitedBody.MAX_BYTES);
        assertEquals(new BackendHttp.Reply(200, body), answer(body).get(20, TimeUnit.SECONDS));
    }

    @Test
    void refusesLargerAnswer() throws Exception {
        CompletableFuture<BackendHttp.Reply> reply = answer("a".repeat(LimitedBody.MAX_BYTES + 1));
        ExecutionException error = assertThrows(ExecutionException.class, () -> reply.get(5, TimeUnit.SECONDS));
        assertInstanceOf(IOException.class, error.getCause());
    }

    @Test
    void dropsAnswerThatNeverEnds() throws Exception {
        CountDownLatch hungUp = new CountDownLatch(1);
        CompletableFuture<BackendHttp.Reply> reply = call(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                while (true) {
                    out.write(' ');
                    out.flush();
                    TimeUnit.MILLISECONDS.sleep(100);
                }
            } catch (IOException e) {
                hungUp.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        ExecutionException error = assertThrows(ExecutionException.class, () -> reply.get(20, TimeUnit.SECONDS));
        assertInstanceOf(TimeoutException.class, error.getCause());
        assertTrue(hungUp.await(5, TimeUnit.SECONDS), "the connection must be closed too");
    }

    private CompletableFuture<BackendHttp.Reply> answer(String body) throws IOException {
        return call(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body.getBytes());
            }
        });
    }

    private CompletableFuture<BackendHttp.Reply> call(HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", handler);
        server.start();
        URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        return new BackendHttp(HttpClient.newHttpClient(), new BackendSettings(url, "key", null))
                .call(Action.GET_CHECK, "en", "{}");
    }
}
