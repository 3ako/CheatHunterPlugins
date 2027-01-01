package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class Moderators {
    static final String PERMISSION = "cheathunter.check";
    static final BasicPlayer AUTOMATIC = new BasicPlayer(new UUID(0, 0), "CheatHunter");

    GameServer server;
    Messages messages;

    void tell(Component message) {
        server.players().stream()
                .filter(online -> online.hasPermission(PERMISSION))
                .forEach(moderator -> moderator.send(message));
    }

    void tellTook(String nick, String moderator) {
        tell(Messages.fill(Messages.forPlayer(messages.moderatorTook(), nick), "moderator", Messages.plain(moderator)));
    }

    // a moderator who has left does not hold the check: otherwise nobody could release the player
    boolean foreign(Checked check, ServerPlayer moderator) {
        UUID owner = check.moderator().id();
        return checksThemselves(check, moderator) || !owner.equals(moderator.id()) && server.player(owner) != null;
    }

    // a moderator who is checked by somebody else must not end it, also when that one has left
    static boolean checksThemselves(Checked check, ServerPlayer moderator) {
        return check.player().equals(moderator.id()) && !check.moderator().id().equals(moderator.id());
    }

    // null: this moderator may change the check
    @Nullable Component refusal(String nick, @Nullable Checked check, ServerPlayer moderator) {
        if (check == null) {
            return Messages.forPlayer(messages.notChecked(), nick);
        }
        return foreign(check, moderator) ? foreignCheck(check) : null;
    }

    Component foreignCheck(Checked check) {
        return messages.foreignCheck(check.nick(), check.moderator().nick());
    }

    static BasicPlayer basic(ServerPlayer player) {
        return new BasicPlayer(player.id(), player.nick());
    }

    static BasicPlayer owner(HeldCheck check) {
        return check.moderatorId() == null
                ? AUTOMATIC
                : new BasicPlayer(id(check.moderatorId()), Objects.requireNonNullElse(check.moderatorName(), "?"));
    }

    static BasicPlayer owner(HeldCheck.Claim claim) {
        return new BasicPlayer(id(claim.moderatorId()), claim.moderatorName());
    }

    private static UUID id(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
        }
    }
}
