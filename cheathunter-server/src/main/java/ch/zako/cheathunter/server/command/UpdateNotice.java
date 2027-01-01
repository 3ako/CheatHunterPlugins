package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.core.backend.UpdateWatch;
import ch.zako.cheathunter.core.backend.message.VersionStatus;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateNotice {
    static final String PERMISSION = "cheathunter.update";
    // permission plugins and the channel to the proxy may not be ready at the join itself
    static final int JOIN_DELAY_SECONDS = 5;

    GameServer server;
    UpdateWatch updates;
    Messages messages;

    public void joined(UUID id) {
        server.later(JOIN_DELAY_SECONDS, () -> {
            ServerPlayer player = server.player(id);
            if (player != null && player.hasPermission(PERMISSION)) {
                updates.status(player).thenAcceptAsync(status -> tell(player, status), server::run);
            }
        });
    }

    private void tell(ServerPlayer player, VersionStatus status) {
        if (!status.supported()) {
            player.send(messages.unsupportedVersion());
        }
        if (status.update() != null) {
            player.send(messages.updateAvailable(status.update()));
        }
    }
}
