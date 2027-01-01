package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.core.backend.message.VersionStatus;
import ch.zako.cheathunter.core.config.PluginVersion;
import jakarta.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateWatch {
    public static final int REFRESH_SECONDS = 3600;

    BackendApi api;
    Logger logger;

    @NonFinal
    @Nullable volatile VersionStatus known;

    public void refresh() {
        ask(null);
    }

    // behind a proxy the first answer may need a player to ask through
    public CompletableFuture<VersionStatus> status(PlatformPlayer asker) {
        VersionStatus last = known;
        return last == null ? ask(asker) : CompletableFuture.completedFuture(last);
    }

    private CompletableFuture<VersionStatus> ask(@Nullable PlatformPlayer asker) {
        return api.versionStatus(asker).whenComplete((status, error) -> {
            if (error != null) {
                logger.debug("Updates are not checked: {}", error.toString());
            } else if (!status.equals(known)) {
                known = status;
                report(status);
            }
        });
    }

    private void report(VersionStatus status) {
        if (!status.supported()) {
            logger.warn(
                    "CheatHunter {} is no longer supported by the site, new checks may not start",
                    PluginVersion.CURRENT);
        }
        if (status.update() != null) {
            logger.warn("CheatHunter {} is out, this is {}", status.update(), PluginVersion.CURRENT);
        }
    }
}
