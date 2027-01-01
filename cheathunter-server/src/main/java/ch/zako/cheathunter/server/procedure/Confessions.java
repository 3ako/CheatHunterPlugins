package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class Confessions {
    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    CheckedPlayers players;
    CheckEnding ending;
    Moderators moderators;
    CheckJournal journal;

    Component confess(String nick, ServerPlayer moderator) {
        if (settings.confessCommands().isEmpty()) {
            return messages.confessOff();
        }
        Checked check = players.byNick(nick);
        Component refusal = moderators.refusal(nick, check, moderator);
        if (refusal != null) {
            return refusal;
        }
        if (!CommandNick.safe(check.nick())) {
            return Messages.forPlayer(messages.unsafeNick(), check.nick());
        }
        confessed(check, Moderators.basic(moderator));
        return Messages.forPlayer(messages.confessed(), check.nick());
    }

    void confess(ServerPlayer player) {
        Checked check = players.get(player.id());
        if (!settings.offersConfession() || check == null || !check.mayConfess()) {
            return;
        }
        if (!CommandNick.safe(check.nick())) {
            moderators.tell(Messages.forPlayer(messages.unsafeNick(), check.nick()));
            return;
        }
        confessed(check, check.moderator());
        moderators.tell(Messages.forPlayer(messages.confessed(), check.nick()));
    }

    private void confessed(Checked check, BasicPlayer moderator) {
        server.logger().info("{} confessed to {}", check.nick(), moderator.nick());
        ending.punish(check, moderator, settings.confessCommands());
        journal.confessed(check, moderator);
        ending.end(check, moderator, CheckEndEvent.Reason.CONFESSED);
    }
}
