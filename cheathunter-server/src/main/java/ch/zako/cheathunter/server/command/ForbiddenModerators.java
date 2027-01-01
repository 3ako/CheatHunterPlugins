package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ForbiddenModerators {
    private static final int JOIN_DELAY_SECONDS = 5;

    GameServer server;
    BackendApi api;
    List<String> commands;

    // permission plugins and the channel to the proxy may not be ready at the join itself
    public void joined(UUID id) {
        server.later(JOIN_DELAY_SECONDS, () -> {
            ServerPlayer player = server.player(id);
            if (player != null) {
                removeIfForbidden(player);
            }
        });
    }

    public void typed(ServerPlayer player, String command) {
        if (commands.stream().anyMatch(command::equalsIgnoreCase)) {
            removeIfForbidden(player);
        }
    }

    private void removeIfForbidden(ServerPlayer player) {
        if (player.hasPermission(Procedure.PERMISSION)) {
            return;
        }
        api.removeModerator(player).whenComplete((removed, error) -> {
            if (error != null) {
                server.logger()
                        .warn(
                                "{} has no {} but may still be in the CheatHunter team: {}",
                                player.nick(),
                                Procedure.PERMISSION,
                                error.toString());
            } else if (removed) {
                server.logger()
                        .info("{} has no {}, removed from the CheatHunter team", player.nick(), Procedure.PERMISSION);
            }
        });
    }
}
