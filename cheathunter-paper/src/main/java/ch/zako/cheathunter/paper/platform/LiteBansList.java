package ch.zako.cheathunter.paper.platform;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import litebans.api.Database;
import lombok.experimental.UtilityClass;
import org.bukkit.plugin.Plugin;

// loaded only when LiteBans is on the server
@UtilityClass
class LiteBansList {
    // LiteBans refuses to ask its database on the main thread
    CompletableFuture<Boolean> banned(Plugin plugin, UUID id) {
        return CompletableFuture.supplyAsync(() -> Database.get().isPlayerBanned(id, null), Background::run)
                .whenComplete((banned, error) -> {
                    if (error != null) {
                        plugin.getSLF4JLogger().warn("LiteBans did not say if {} is banned", id, error);
                    }
                });
    }
}
