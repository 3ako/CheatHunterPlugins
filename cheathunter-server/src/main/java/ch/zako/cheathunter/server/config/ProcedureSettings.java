package ch.zako.cheathunter.server.config;

import java.util.List;
import java.util.Set;
import lombok.With;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;

@ConfigSerializable
public record ProcedureSettings(
        boolean enabled,
        boolean freeze,
        Set<String> allowedCommands,
        Place teleport,
        String teleportWarp,
        int returnSeconds,
        boolean title,
        boolean dialog,
        int reminderSeconds,
        int timerSeconds,
        int callDelaySeconds,
        List<String> timeoutCommands,
        @With List<String> quitCommands,
        @With boolean quitCommandsBehindProxy,
        int moderatorWaitSeconds,
        boolean queueBar,
        boolean checkChat,
        List<String> confessCommands,
        String confessButton,
        String clientPage) {
    // hidden: this server is behind a proxy that does not tell a quit from a change of the server
    public ProcedureSettings behindProxy(boolean hidden) {
        if (!hidden) {
            return withQuitCommandsBehindProxy(false);
        }
        return quitCommandsBehindProxy ? this : withQuitCommands(List.of());
    }

    public boolean offersConfession() {
        return !confessButton.isBlank() && !confessCommands.isEmpty();
    }

    public boolean teleports() {
        return !teleportWarp.isEmpty() || !teleport.world().isEmpty();
    }
}
