package ch.zako.cheathunter.core.check;

import ch.zako.cheathunter.core.backend.BackendLink;
import com.google.gson.Gson;
import jakarta.annotation.Nullable;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BackendEvents {
    private static final Gson GSON = new Gson();

    BackendLink link;

    void playerOnline(UUID check, @Nullable String server, @Nullable String ipHash) {
        send(new Event(Event.Type.PLAYER_ONLINE, check, server, ipHash));
    }

    void playerOffline(UUID check) {
        send(new Event(Event.Type.PLAYER_OFFLINE, check, null, null));
    }

    void burstStarted(UUID check) {
        send(new Event(Event.Type.BURST_STARTED, check, null, null));
    }

    void burstFinished(UUID check) {
        send(new Event(Event.Type.BURST_FINISHED, check, null, null));
    }

    private void send(Event event) {
        link.send(GSON.toJson(event));
    }
}
