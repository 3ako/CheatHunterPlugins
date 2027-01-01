package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.message.MemberRef;
import ch.zako.cheathunter.core.backend.message.WatchedModerators;
import com.google.gson.Gson;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModeratorRemoval {
    public static final int NOT_WATCHED = 204;
    public static final long REFRESH_SECONDS = 300;

    private static final Gson GSON = new Gson();

    Http http;
    Logger logger;
    ReentrantLock lock = new ReentrantLock();

    @NonFinal
    Set<String> moderators = new HashSet<>();

    public interface Http {
        CompletableFuture<Reply> call(Action action, String language, String body);
    }

    public void refresh() {
        http.call(Action.WATCH_MODERATORS, "", "{}").thenAccept(this::update).exceptionally(error -> {
            logger.debug("Moderators to watch are not updated", error);
            return null;
        });
    }

    // one attempt per refresh: a refused or failed removal is not repeated on every command
    public CompletableFuture<Reply> remove(UUID moderator, String language) {
        lock.lock();
        try {
            if (!moderators.remove(moderator.toString())) {
                return CompletableFuture.completedFuture(new Reply(NOT_WATCHED, ""));
            }
        } finally {
            lock.unlock();
        }
        return http.call(Action.REMOVE_MODERATOR, language, GSON.toJson(new MemberRef(moderator)));
    }

    private void update(Reply reply) {
        if (reply.status() >= 500) {
            return;
        }
        WatchedModerators watched = reply.ok() ? reply.as(WatchedModerators.class) : new WatchedModerators(List.of());
        lock.lock();
        try {
            moderators = new HashSet<>(watched.ids());
        } finally {
            lock.unlock();
        }
    }
}
