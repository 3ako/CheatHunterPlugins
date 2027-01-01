package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.kyori.adventure.text.Component;

// only on the thread of GameServer.run
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Procedure {
    public static final String PERMISSION = Moderators.PERMISSION;
    public static final String CALL_COMMAND = PlayerScreen.CALL_COMMAND;

    GameServer server;
    ProcedureSettings settings;
    Messages messages;
    HoldingPlace place;
    CheckedPlayers players = new CheckedPlayers();
    Moderators moderators;
    ReturnCountdowns returns;
    ReleaseOutbox outbox;
    HeldChecks held;
    CheckJournal journal;
    PlayerScreen screen;
    CheckEnding ending;
    Confessions confessions;
    ModeratorCalls calls;
    CheckTimeouts timeouts;
    QuitPunisher quits;
    Departures departures;
    HoldSync sync;
    CheckStart start;

    @NonFinal
    CheckBackend backend;

    public Procedure(
            GameServer server,
            ProcedureSettings settings,
            List<String> commands,
            Messages messages,
            EventBus events,
            CheckLog log,
            CheckWindow window,
            HoldingPlace place) {
        this.server = server;
        this.settings = settings;
        this.messages = messages;
        this.place = place;
        Supplier<CheckBackend> connected = () -> backend;
        moderators = new Moderators(server, messages);
        TimerBars timers = new TimerBars(server, messages);
        returns = new ReturnCountdowns(server, messages, place, settings.returnSeconds());
        outbox = new ReleaseOutbox(server, connected);
        held = new HeldChecks(outbox);
        journal = new CheckJournal(events, log);
        screen = new PlayerScreen(
                server, settings, messages, window, place, players, moderators, this::callModerator, this::confess);
        OutcomeCommands outcomeCommands = new OutcomeCommands(server, messages, moderators);
        ending = new CheckEnding(
                server,
                messages,
                connected,
                players,
                screen,
                returns,
                held,
                outcomeCommands,
                moderators,
                journal,
                this::appeared);
        confessions = new Confessions(server, settings, messages, players, ending, moderators, journal);
        calls = new ModeratorCalls(
                server, settings, commands, messages, connected, players, screen, timers, moderators);
        timeouts = new CheckTimeouts(
                server, settings, messages, connected, players, screen, held, ending, calls, moderators);
        quits = new QuitPunisher(server, settings, outcomeCommands);
        departures = new Departures(
                server, settings, messages, connected, players, held, ending, quits, moderators, journal);
        sync = new HoldSync(
                server, settings, messages, players, screen, returns, timers, outbox, held, ending, calls, departures);
        start = new CheckStart(
                server,
                settings,
                messages,
                players,
                screen,
                returns,
                timers,
                outbox,
                held,
                calls,
                departures,
                moderators);
        window.onWalk(screen::triedToWalk);
        if (settings.reminderSeconds() > 0) {
            server.repeat(settings.reminderSeconds(), screen::remind);
        }
        if (settings.timerSeconds() > 0 || settings.moderatorWaitSeconds() > 0 || settings.returnSeconds() > 0) {
            server.repeat(1, () -> {
                returns.tick();
                timeouts.tick();
            });
        }
    }

    public void connect(CheckBackend connected) {
        backend = connected;
        outbox.sendAll();
    }

    // before connect
    public void takeOver(Procedure old) {
        outbox.takeOver(old.outbox);
    }

    public void onChange(Consumer<UUID> listener) {
        players.onChange(listener);
    }

    // held: the check was asked for with hold
    public void start(
            StartedCheck check, UUID id, String nick, @Nullable ServerPlayer moderator, Release release, boolean held) {
        start.start(check, id, nick, moderator, release, held);
    }

    public void stop() {
        quits.stop(nick -> players.byNick(nick) != null);
        players.forEach(check -> {
            check.closeTimer();
            journal.write(check, "interrupted");
        });
        // an open dialog keeps this procedure after a reload
        players.clear();
    }

    public void update(HoldUpdate update) {
        // no backend: other plugins run the checks
        if (settings.enabled() && backend != null) {
            sync.update(update);
        }
    }

    public void uploaded(UUID checkId) {
        sync.uploaded(checkId);
    }

    public void pcRecentlyChecked(UUID checkId, @Nullable String earlierUrl) {
        ending.pcRecentlyChecked(checkId, earlierUrl);
    }

    public void clientStarted(UUID id) {
        screen.clientStarted(id);
    }

    public void queueStarted() {
        calls.queueStarted();
    }

    public void queueStopped() {
        calls.queueStopped();
    }

    public Component changeTimer(String nick, ServerPlayer moderator, Consumer<Countdown> change) {
        Checked check = players.byNick(nick);
        Component refusal = moderators.refusal(nick, check, moderator);
        if (refusal != null) {
            return refusal;
        }
        if (check.timer() == null || check.clientStarted()) {
            return Messages.forPlayer(messages.noTimer(), check.nick());
        }
        return check.timer().change(change);
    }

    @Nullable public Component release(String nick, ServerPlayer moderator) {
        Checked check = players.byNick(nick);
        if (check == null) {
            return null;
        }
        if (moderators.foreign(check, moderator)) {
            return moderators.foreignCheck(check);
        }
        if (!check.held()) {
            backend.cancel(moderator, check.id());
        }
        ending.releaseBy(check, moderator);
        return Messages.forPlayer(messages.released(), check.nick());
    }

    // null: no check here, or one that this moderator may change
    @Nullable public Component foreign(UUID id, ServerPlayer moderator) {
        Checked check = players.get(id);
        return check != null && moderators.foreign(check, moderator) ? moderators.foreignCheck(check) : null;
    }

    // whoever started the check: it waits for any moderator. False: another server holds the player
    public boolean release(UUID checkId, ServerPlayer moderator) {
        Checked check = players.byCheck(checkId);
        if (check == null) {
            return false;
        }
        ending.releaseBy(check, moderator);
        return true;
    }

    @Nullable public Component take(String nick, ServerPlayer moderator) {
        return calls.take(nick, moderator);
    }

    public void callModerator(ServerPlayer player) {
        calls.call(player);
    }

    public Component confess(String nick, ServerPlayer moderator) {
        return confessions.confess(nick, moderator);
    }

    void confess(ServerPlayer player) {
        confessions.confess(player);
    }

    public void appeared(ServerPlayer player) {
        UUID id = player.id();
        boolean back = departures.cameBack(id);
        if (!players.contains(id)) {
            sync.hold(player, false);
        }
        if (!players.contains(id)) {
            returns.stop(player);
            place.giveBack(player);
            return;
        }
        if (back) {
            departures.tellBack(player.nick());
        }
        // a client still loading the world drops the dialog
        server.later(1, () -> {
            ServerPlayer online = server.player(id);
            if (online != null && players.contains(id)) {
                screen.apply(online);
            }
        });
    }

    // quit: not a kick, and nowhere else on the network either
    public void left(ServerPlayer player, @Nullable String kickReason, boolean quit) {
        returns.left(player);
        departures.left(player, kickReason, quit);
    }

    public void teleported(ServerPlayer player) {
        returns.teleported(player);
    }

    public void chat(ServerPlayer player, String text) {
        // the text last: a placeholder typed by the player stays as it is
        Component message =
                Messages.fill(Messages.forPlayer(messages.checkChat(), player.nick()), "message", Messages.plain(text));
        moderators.tell(message);
        player.send(message);
        server.console().send(message);
    }

    public void tellModerators(Component message) {
        moderators.tell(message);
    }

    public boolean enabled() {
        return settings.enabled();
    }

    // a proxy or a backend without lists would never hear of the end
    public boolean holds() {
        return settings.enabled() && held.listed();
    }

    public List<String> nicks() {
        return players.nicks();
    }

    public boolean checks(UUID id) {
        return players.contains(id);
    }

    public boolean frozen(UUID id) {
        return settings.freeze() && players.contains(id);
    }

    boolean waitsForClient(UUID id) {
        return players.waitsForClient(id);
    }
}
