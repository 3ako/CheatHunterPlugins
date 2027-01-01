package ch.zako.cheathunter.core;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendHttp;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.BackendLink;
import ch.zako.cheathunter.core.backend.ModeratorRemoval;
import ch.zako.cheathunter.core.check.ActiveChecks;
import ch.zako.cheathunter.core.check.BackendCommands;
import ch.zako.cheathunter.core.check.BackendEvents;
import ch.zako.cheathunter.core.check.OnlinePlayer;
import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.outbound.ProxyTunnel;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import jakarta.annotation.Nullable;
import java.net.http.HttpClient;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.slf4j.Logger;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheatHunter {
    BackendLink link;

    @Nullable ProxyTunnel tunnel;

    BackendHttp http;

    @Getter
    @Accessors(fluent = true)
    ActiveChecks checks;

    ModeratorRemoval removal;

    public CheatHunter(
            BackendSettings settings,
            Logger logger,
            Consumer<OnlinePlayer> clientStarted,
            Consumer<HoldUpdate> held,
            Consumer<QueueUpdate> queue) {
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "CheatHunter");
            thread.setDaemon(true);
            return thread;
        });
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(BackendHttp.TIMEOUT);
        tunnel = settings.proxy() == null ? null : new ProxyTunnel(settings, logger);
        if (tunnel != null) {
            logger.info("Connecting to CheatHunter through the {}", settings.proxy());
            builder.proxy(tunnel);
        }
        HttpClient client = builder.build();
        http = new BackendHttp(client, settings);
        removal = new ModeratorRemoval(http::call, logger);
        timer.scheduleWithFixedDelay(removal::refresh, 0, ModeratorRemoval.REFRESH_SECONDS, TimeUnit.SECONDS);
        link = new BackendLink(client, settings, logger, timer);
        checks = new ActiveChecks(timer, new BackendEvents(link), clientStarted, logger);
        link.start(
                new BackendCommands(checks, held, queue, logger)::handle,
                () -> {
                    checks.clear();
                    held.accept(HoldUpdate.link(HoldUpdate.Link.DOWN));
                },
                () -> {
                    checks.clear();
                    held.accept(HoldUpdate.link(HoldUpdate.Link.REFUSED));
                });
    }

    // asker: null only where the action does not need one
    public CompletableFuture<Reply> call(@Nullable PlatformPlayer asker, Action action, String language, String body) {
        return action == Action.REMOVE_MODERATOR
                ? removal.remove(asker.id(), language)
                : http.call(action, language, body);
    }

    public void stop() {
        link.stop();
        if (tunnel != null) {
            tunnel.close();
        }
    }
}
