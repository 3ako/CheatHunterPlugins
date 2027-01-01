package ch.zako.cheathunter.paper;

import ch.zako.cheathunter.api.CheatHunterApi;
import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheatHunterEvents;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.server.command.CheckToggle;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.bukkit.Bukkit;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class PaperApi implements CheatHunterApi {
    GameServer server;
    BackendApi api;
    EventBus events;
    // null: api-only, other plugins run the check
    @NonFinal
    @Setter(AccessLevel.PACKAGE)
    @Accessors(fluent = true)
    @Nullable CheckToggle toggle;

    @Override
    public CheatHunterEvents events() {
        return events;
    }

    @Override
    public Optional<PlatformPlayer> player(UUID id) {
        return Optional.ofNullable(server.player(id));
    }

    @Override
    public Optional<PlatformPlayer> player(String nick) {
        return Optional.ofNullable(server.player(nick));
    }

    @Override
    public CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, PlatformPlayer moderator) {
        requireMainThread();
        return api.startCheck(online(player), online(moderator));
    }

    @Override
    public CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, Release release) {
        requireMainThread();
        ServerPlayer checked = online(player);
        return toggle == null ? api.startCheck(checked, null) : toggle.startAutomatic(checked, release);
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("startCheck must be called from the main thread");
        }
    }

    private ServerPlayer online(PlatformPlayer player) {
        ServerPlayer online = server.player(player.id());
        if (online == null) {
            throw new IllegalArgumentException(player.nick() + " is not online");
        }
        return online;
    }
}
