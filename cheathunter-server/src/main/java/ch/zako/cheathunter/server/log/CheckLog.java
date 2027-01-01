package ch.zako.cheathunter.server.log;

import ch.zako.cheathunter.server.config.CheckLogSettings;
import jakarta.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.AccessLevel;
import lombok.SneakyThrows;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheckLog {
    private static final int STOP_SECONDS = 15;

    Logger logger;
    Executor background;

    @Nullable CheckStorage storage;

    // each write starts after the previous one: the storages are not thread-safe
    @NonFinal
    CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);

    public CheckLog(CheckLogSettings settings, Path directory, Logger logger, Executor background) {
        this.logger = logger;
        this.background = background;
        storage = switch (settings.type()) {
            case NONE -> null;
            case FILE -> new CsvStorage(directory.resolve("checks.csv"), settings.serverName());
            case MYSQL -> new MysqlStorage(settings.mysql(), settings.serverName());
        };
        if (storage != null) {
            writes = writes.thenRunAsync(this::prepare, background);
        }
    }

    public boolean enabled() {
        return storage != null;
    }

    // after the writes before it, so it sees them
    public CompletableFuture<List<LoggedCheck>> find(String nick, int limit) {
        return writes.thenApplyAsync(done -> read(nick, limit), background);
    }

    @SneakyThrows({IOException.class, SQLException.class})
    private List<LoggedCheck> read(String nick, int limit) {
        try {
            return storage.find(nick, limit);
        } catch (SQLException e) {
            throw withoutLogin(e);
        }
    }

    public void add(CheckRecord check) {
        if (storage != null) {
            writes = writes.thenRunAsync(() -> write(check), background);
        }
    }

    @SneakyThrows({InterruptedException.class, ExecutionException.class})
    public void stop() {
        try {
            writes.get(STOP_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            logger.warn("The check log did not finish in {} seconds, the last checks may be missing", STOP_SECONDS);
        }
    }

    private void prepare() {
        try {
            storage.prepare();
        } catch (SQLException e) {
            logger.warn("The check log is not available", withoutLogin(e));
        } catch (Exception e) {
            logger.warn("The check log is not available", e);
        }
    }

    private void write(CheckRecord check) {
        try {
            storage.write(check);
        } catch (SQLException e) {
            logger.warn("The check was not written to the check log: {}", check, withoutLogin(e));
        } catch (Exception e) {
            // the console keeps what the storage has lost
            logger.warn("The check was not written to the check log: {}", check, e);
        }
    }

    // MySQL puts the login and the IP into its message
    private static SQLException withoutLogin(SQLException e) {
        return new SQLException(
                e.getClass().getSimpleName() + ", MySQL error " + e.getErrorCode(), e.getSQLState(), e.getErrorCode());
    }
}
