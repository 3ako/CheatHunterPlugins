package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheckResultEvent.Verdict;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.backend.message.CreatedCheck;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.event.EventBus;
import jakarta.annotation.Nullable;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.With;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ResultWatch {
    // one request a tick at most: the key has a limit per minute, starting checks must not run into it
    public static final int TICK_SECONDS = 2;
    private static final long PAUSE = Duration.ofSeconds(10).toNanos();
    // only the verdict is left to wait for
    private static final long PAUSE_UPLOADED = Duration.ofSeconds(60).toNanos();
    private static final long LIFETIME = Duration.ofHours(3).toNanos();

    Function<UUID, CompletableFuture<CheckStatus>> backend;
    EventBus events;
    Map<UUID, Watched> checks = new ConcurrentHashMap<>();

    StartedCheck add(CreatedCheck check, PlatformPlayer player, @Nullable PlatformPlayer moderator) {
        long now = System.nanoTime();
        Watched watched = checks.computeIfAbsent(
                check.id(),
                id -> new Watched(check, new CompletableFuture<>(), basic(player), basic(moderator), now, now + PAUSE));
        // a copy: a caller cancelling its own must not affect the others
        return new Started(
                check.id(),
                check.code(),
                check.repeated(),
                check.url(),
                watched.verdict().copy());
    }

    // a player of the server would be kept in memory long after they have left
    @Nullable private static PlatformPlayer basic(@Nullable PlatformPlayer player) {
        return player == null ? null : new BasicPlayer(player.id(), player.nick());
    }

    // events fire on this executor
    public void tick(Executor executor, Consumer<UUID> uploaded, BiConsumer<UUID, String> pcRecentlyChecked) {
        tick(System.nanoTime(), executor, uploaded, pcRecentlyChecked);
    }

    void tick(long now, Executor executor, Consumer<UUID> uploaded, BiConsumer<UUID, String> pcRecentlyChecked) {
        checks.values().stream()
                .min(Comparator.comparingLong(watched -> watched.askAt() - now))
                .filter(watched -> watched.askAt() - now <= 0)
                .ifPresent(watched -> {
                    UUID id = watched.check().id();
                    checks.replace(id, watched.withAskAt(now + PAUSE));
                    backend.apply(id)
                            .whenCompleteAsync(
                                    (status, error) -> {
                                        boolean late = now - watched.addedAt() > LIFETIME;
                                        // an unreachable backend is asked again, its connection logs the reason
                                        if (error == null) {
                                            if (status.uploaded()) {
                                                checks.computeIfPresent(
                                                        id, (key, same) -> same.withAskAt(now + PAUSE_UPLOADED));
                                            }
                                            answered(watched, status, late, uploaded, pcRecentlyChecked);
                                        } else if (late) {
                                            finish(watched, Verdict.NO_DATA, null);
                                        }
                                    },
                                    executor);
                });
    }

    private void answered(
            Watched watched,
            CheckStatus status,
            boolean late,
            Consumer<UUID> uploaded,
            BiConsumer<UUID, String> pcRecentlyChecked) {
        if (status.pcRecentlyChecked()) {
            pcRecentlyChecked.accept(watched.check().id(), status.earlierUrl());
            finish(watched, Verdict.PC_RECENTLY_CHECKED, status.earlierUrl());
            return;
        }
        if (status.uploaded()) {
            uploaded.accept(watched.check().id());
        }
        if (status.judged() || late && status.verdict() != null) {
            finish(watched, verdict(status.verdict()), null);
        } else if (status.endedWithoutData() || late) {
            finish(watched, Verdict.NO_DATA, null);
        }
    }

    private void finish(Watched watched, Verdict verdict, @Nullable String earlierUrl) {
        // a slow answer may come after the next one
        if (checks.remove(watched.check().id()) != null) {
            events.fireResult(
                    watched.check().id(),
                    watched.player(),
                    watched.moderator(),
                    verdict,
                    watched.check().url(),
                    earlierUrl);
            watched.verdict().complete(verdict);
        }
    }

    private static Verdict verdict(String verdict) {
        return switch (verdict) {
            case "clean" -> Verdict.CLEAN;
            case "banned" -> Verdict.BANNED;
            default -> Verdict.REVIEW;
        };
    }

    @With
    private record Watched(
            CreatedCheck check,
            CompletableFuture<Verdict> verdict,
            PlatformPlayer player,
            @Nullable PlatformPlayer moderator,
            long addedAt,
            long askAt) {}

    private record Started(
            UUID id, @Nullable String code, boolean repeated, String url, CompletableFuture<Verdict> verdict)
            implements StartedCheck {}
}
