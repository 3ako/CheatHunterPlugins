package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class PlayerScreen {
    static final String CALL_COMMAND = "cantdownload";

    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    CheckWindow window;
    HoldingPlace place;
    CheckedPlayers players;
    Moderators moderators;

    Consumer<ServerPlayer> call;
    Consumer<ServerPlayer> confess;

    // within the last second, by walking
    Set<UUID> reopened = new HashSet<>();

    void apply(ServerPlayer player) {
        if (settings.freeze()) {
            player.leaveVehicleAndInventory();
        }
        String code = players.get(player.id()).code();
        if (code != null) {
            player.updateCommands();
            sendCode(player, code);
        }
        if (settings.teleports()) {
            // the loading screen of another world closes a dialog sent before it
            place.takeAway(player)
                    .whenCompleteAsync(
                            (done, error) -> {
                                if (!Boolean.TRUE.equals(done)) {
                                    tellNotTaken(player.id());
                                }
                                show(player.id());
                            },
                            server::run);
        } else {
            show(player.id());
        }
    }

    private void tellNotTaken(UUID id) {
        Checked check = players.get(id);
        if (check != null && server.player(id) != null) {
            moderators.tell(Messages.forPlayer(messages.notTaken(), check.nick()));
        }
    }

    void show(UUID id) {
        ServerPlayer player = server.player(id);
        if (player == null || !players.contains(id)) {
            return;
        }
        if (settings.title()) {
            player.title(messages.title(), messages.subtitle());
        }
        reopen(player);
    }

    void clientStarted(UUID id) {
        Checked check = players.update(id, Checked::started);
        if (check != null && check.timer() != null) {
            check.timer().clientStarted();
        }
        ServerPlayer player = server.player(id);
        if (check != null && player != null) {
            closeDialog(player);
        }
    }

    // the window covers the chat: the player may close it, but not walk around without it
    void triedToWalk(ServerPlayer player) {
        UUID id = player.id();
        // every window keeps its buttons in memory for hours, and a client can press keys without end
        if (settings.freeze() && players.waitsForClient(id) && reopened.add(id)) {
            server.later(1, () -> reopened.remove(id));
            reopen(player);
        }
    }

    private void back(ServerPlayer player) {
        if (reopened.add(player.id())) {
            server.later(1, () -> reopened.remove(player.id()));
            reopen(player);
        } else {
            // its buttons work once, so it must not stay open
            window.close(player);
        }
    }

    void reopen(ServerPlayer player) {
        if (!settings.dialog() || !players.waitsForClient(player.id())) {
            return;
        }
        Checked check = players.get(player.id());
        window.show(
                player,
                check.code(),
                check.canCall() ? call : null,
                settings.offersConfession() && check.mayConfess() ? confess : null,
                this::back);
    }

    void closeDialog(ServerPlayer player) {
        if (settings.dialog()) {
            window.close(player);
        }
        player.updateCommands();
    }

    void remind() {
        players.forEach(check -> {
            ServerPlayer player = server.player(check.player());
            if (player != null && check.waitsForClient()) {
                sendCode(player, check.code());
            }
        });
    }

    void sendCode(ServerPlayer player, String code) {
        Component page = Component.text(settings.clientPage())
                .clickEvent(ClickEvent.openUrl(settings.clientPage() + "#" + code));
        player.send(Messages.fill(Messages.fill(messages.playerCode(), "code", Messages.copyable(code)), "page", page));
        if (players.waitsForClient(player.id()) && players.get(player.id()).canCall()) {
            sendCallButton(player);
        }
    }

    void sendCallButton(ServerPlayer player) {
        player.send(messages.playerCall().clickEvent(ClickEvent.runCommand("/" + CALL_COMMAND)));
    }
}
