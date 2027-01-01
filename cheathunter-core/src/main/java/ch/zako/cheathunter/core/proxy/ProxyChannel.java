package ch.zako.cheathunter.core.proxy;

import ch.zako.cheathunter.core.backend.Action;
import com.google.gson.Gson;
import jakarta.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.With;
import lombok.experimental.UtilityClass;

@UtilityClass
public class ProxyChannel {
    public final String ID = "cheathunter:proxy";

    // to the game server of the player who has started CheatHunter
    public final byte[] CLIENT_STARTED = {};

    private final Gson GSON = new Gson();

    public byte[] encode(Record message) {
        return GSON.toJson(message).getBytes(StandardCharsets.UTF_8);
    }

    public <T extends Record> T decode(byte[] data, Class<T> type) {
        return GSON.fromJson(new String(data, StandardCharsets.UTF_8), type);
    }

    // action null: a newer server asks for something unknown here
    public record Request(
            UUID id,
            @Nullable Action action,
            String language,
            @With String body) {
        public <T extends Record> T as(Class<T> type) {
            return GSON.fromJson(body, type);
        }
    }

    public record Answer(UUID id, int status, String body) {}
}
