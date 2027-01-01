package ch.zako.cheathunter.server.platform;

import jakarta.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;

public interface GameServer {
    Logger logger();

    @Nullable ServerPlayer player(UUID id);

    @Nullable ServerPlayer player(String nick);

    List<ServerPlayer> players();

    // by the server itself or LiteBans, on any server. The answer may come on another thread
    CompletableFuture<Boolean> banned(UUID id);

    // a ban by IP does not name the player
    boolean addressBanned(ServerPlayer player);

    Sender console();

    // false: there is no such command
    boolean runConsoleCommand(String command);

    Bar createBar();

    // tasks of all three run on one thread, the same for every check
    void run(Runnable task);

    void later(int seconds, Runnable task);

    // for what the backend or a database has not answered
    default void retry(Runnable task) {
        later(30, task);
    }

    default void retry(boolean firstTry, String problem, @Nullable Throwable error, Runnable task) {
        if (firstTry) {
            logger().warn("{}, retrying: {}", problem, String.valueOf(error));
        }
        retry(task);
    }

    default void warnOnFailure(CompletableFuture<?> request, String problem) {
        request.whenComplete((done, error) -> {
            if (error != null) {
                logger().warn("{}: {}", problem, error.toString());
            }
        });
    }

    void repeat(int seconds, Runnable task);
}
