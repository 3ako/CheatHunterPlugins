package ch.zako.cheathunter.core.check;

import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BackendCommands {
    private static final Gson GSON = new Gson();

    ActiveChecks checks;
    Consumer<HoldUpdate> held;
    // never called by a backend without the queue
    Consumer<QueueUpdate> queue;
    Logger logger;

    public void handle(String text) {
        try {
            JsonObject json = GSON.fromJson(text, JsonObject.class);
            String name = json.get("type").getAsString();
            switch (name) {
                case "checks" -> held(GSON.fromJson(json, HeldChecks.class));
                case "watch" -> GSON.fromJson(json, Watch.class).run(checks);
                case "unwatch" -> GSON.fromJson(json, Unwatch.class).run(checks);
                case "burst" -> GSON.fromJson(json, Burst.class).run(checks);
                default -> logger.warn("Unknown message from CheatHunter: {}", name.replaceAll("\\p{C}", ""));
            }
        } catch (RuntimeException e) {
            logger.warn("Bad message from CheatHunter", e);
        }
    }

    private void held(HeldChecks list) {
        list.checks().forEach(HeldCheck::validate);
        held.accept(HoldUpdate.list(list.checks()));
        if (list.queue()) {
            queue.accept(QueueUpdate.of(list.checks()));
        }
    }

    private record HeldChecks(List<HeldCheck> checks, boolean queue) {}

    private record Watch(UUID checkId, String player, String salt) {
        void run(ActiveChecks checks) {
            checks.watch(checkId, player, salt);
        }
    }

    private record Unwatch(UUID checkId) {
        void run(ActiveChecks checks) {
            checks.unwatch(checkId);
        }
    }

    private record Burst(UUID checkId, String slots, int slotMs, int slotBytes) {
        void run(ActiveChecks checks) {
            checks.burst(checkId, slots, slotMs, slotBytes);
        }
    }
}
