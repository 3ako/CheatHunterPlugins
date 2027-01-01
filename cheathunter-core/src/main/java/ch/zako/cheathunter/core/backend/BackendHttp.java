package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.config.PluginVersion;
import com.google.gson.Gson;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BackendHttp {
    public static final Duration TIMEOUT = Duration.ofSeconds(10);

    HttpClient http;
    BackendSettings settings;

    public CompletableFuture<Reply> call(Action action, String language, String body) {
        HttpRequest request = HttpRequest.newBuilder(settings.action(action.wireName()))
                .header("Authorization", "Bearer " + settings.key())
                .header("Content-Type", "application/json")
                .header("Accept-Language", language)
                .header("X-Plugin-Version", PluginVersion.CURRENT)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        CompletableFuture<HttpResponse<String>> sent = http.sendAsync(request, head -> new LimitedBody());
        // before Java 26 the timeout of HttpRequest ends at the headers
        return sent.copy()
                .orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS)
                .whenComplete((response, error) -> sent.cancel(true))
                .thenApply(response -> new Reply(response.statusCode(), response.body()));
    }

    public record Reply(int status, String body) {
        public static final Reply UNAVAILABLE = new Reply(502, "");

        private static final Gson GSON = new Gson();

        public static Reply of(Record body) {
            return new Reply(200, GSON.toJson(body));
        }

        public boolean ok() {
            return status == 200;
        }

        public <T> T as(Class<T> type) {
            return GSON.fromJson(body, type);
        }
    }
}
