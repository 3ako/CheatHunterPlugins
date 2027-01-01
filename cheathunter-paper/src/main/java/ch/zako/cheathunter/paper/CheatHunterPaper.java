package ch.zako.cheathunter.paper;

import ch.zako.cheathunter.api.CheatHunterApi;
import ch.zako.cheathunter.api.CheatHunterProvider;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.ResultWatch;
import ch.zako.cheathunter.core.backend.Transport;
import ch.zako.cheathunter.core.backend.UpdateWatch;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.paper.backend.HoldRequests;
import ch.zako.cheathunter.paper.backend.SiteConnection;
import ch.zako.cheathunter.paper.command.ModeratorListener;
import ch.zako.cheathunter.paper.command.PaperCommands;
import ch.zako.cheathunter.paper.command.UpdateListener;
import ch.zako.cheathunter.paper.menu.PaperQueueMenu;
import ch.zako.cheathunter.paper.network.Connections;
import ch.zako.cheathunter.paper.platform.Background;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.paper.platform.PaperServer;
import ch.zako.cheathunter.paper.platform.ProxyDetection;
import ch.zako.cheathunter.paper.procedure.CheckChatListener;
import ch.zako.cheathunter.paper.procedure.CheckDialog;
import ch.zako.cheathunter.paper.procedure.OwnTeleports;
import ch.zako.cheathunter.paper.procedure.PaperHoldingPlace;
import ch.zako.cheathunter.paper.procedure.ProcedureListener;
import ch.zako.cheathunter.paper.queue.BungeeChannel;
import ch.zako.cheathunter.paper.queue.QueueListener;
import ch.zako.cheathunter.server.command.ApiBackend;
import ch.zako.cheathunter.server.command.CheckToggle;
import ch.zako.cheathunter.server.command.ForbiddenModerators;
import ch.zako.cheathunter.server.command.Replies;
import ch.zako.cheathunter.server.command.UpdateNotice;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.config.Settings;
import ch.zako.cheathunter.server.log.CheckLog;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.procedure.Procedure;
import ch.zako.cheathunter.server.queue.ModeratorQueue;
import jakarta.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import lombok.AccessLevel;
import lombok.SneakyThrows;
import lombok.experimental.FieldDefaults;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class CheatHunterPaper extends JavaPlugin {
    Transport transport;

    Messages current;

    final EventBus events = new EventBus();

    // other plugins keep these: a reload replaces only what is behind them
    final BackendApi api = new BackendApi((moderator, action, body) -> transport.call(moderator, action, body), events);

    final PaperServer server = new PaperServer(this);

    final PaperApi paperApi = new PaperApi(server, api, events);

    @Nullable CheckToggle toggle;

    @Nullable Procedure procedure;

    // null: the procedure is off
    @Nullable ModeratorQueue queue;

    @Nullable BungeeChannel bungee;

    @Nullable CheckLog checkLog;

    // null: behind a proxy that this plugin is not on, or this server does not let plugins see connections
    @Nullable Connections connections;

    final PaperCommands commands = new PaperCommands(this, server, api, this::reload);

    final SiteConnection site = new SiteConnection(this, server);

    @Override
    @SneakyThrows
    public void onEnable() {
        Path directory = getDataFolder().toPath();
        Settings settings = Settings.load(directory);
        start(directory, settings, Messages.load(directory, settings.language()));
        getServer().getServicesManager().register(CheatHunterApi.class, paperApi, this, ServicePriority.Normal);
        CheatHunterProvider.register(paperApi);
    }

    @Override
    public void onDisable() {
        CheatHunterProvider.unregister();
        stop();
        if (connections != null) {
            connections.uninstall();
        }
        // not in a reload: it would hold the main thread, and the writes end by themselves
        if (checkLog != null) {
            checkLog.stop();
        }
    }

    private void reload(Sender sender) {
        Path directory = getDataFolder().toPath();
        Settings settings;
        Messages messages;
        try {
            settings = Settings.load(directory);
            messages = Messages.load(directory, settings.language());
        } catch (IOException | RuntimeException e) {
            getSLF4JLogger().warn("The config was not reloaded, the old one is still in use: {}", e.getMessage());
            sender.send(current.reloadFailed());
            return;
        }
        if (toggle != null && toggle.busy()) {
            sender.send(messages.reloadBusy());
            return;
        }
        stop();
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        start(directory, settings, messages);
        getServer().getOnlinePlayers().forEach(Player::updateCommands);
        getSLF4JLogger().info("The config was reloaded");
        sender.send(messages.reloaded());
    }

    private void start(Path directory, Settings settings, Messages messages) {
        current = messages;
        checkLog = new CheckLog(settings.checkLog(), directory, getSLF4JLogger(), Background::run);
        PaperHoldingPlace place = new PaperHoldingPlace(this, settings.procedure());
        boolean standalone = settings.mode() == Settings.Mode.STANDALONE;
        boolean behindProxy = ProxyDetection.behindProxy(getServer());
        boolean hiddenProxy = standalone && behindProxy;
        ProcedureSettings procedureSettings = settings.procedure().behindProxy(hiddenProxy);
        procedure = createProcedure(settings, procedureSettings, messages, place);
        transport = settings.mode() == Settings.Mode.PROXY
                ? site.throughProxy(settings, procedure, this::updateQueue, behindProxy)
                : site.direct(settings, procedure, this::updateHeld, this::updateQueue);
        if (!settings.apiOnly() && procedure.enabled()) {
            logPunishments(settings.procedure(), procedureSettings, hiddenProxy);
        }
        if (!hiddenProxy) {
            watchConnections(!standalone);
        }
        listen(settings, procedureSettings, messages, place, standalone);
        server.players().forEach(procedure::appeared);
        server.repeat(
                ResultWatch.TICK_SECONDS,
                () -> api.results().tick(server::run, procedure::uploaded, procedure::pcRecentlyChecked));
        Replies replies = new Replies(server, messages, settings.commands().get(0));
        toggle = settings.apiOnly()
                ? null
                : new CheckToggle(
                        server,
                        api,
                        messages,
                        procedure,
                        replies,
                        settings.commands().get(0));
        if (toggle != null) {
            procedure.connect(new ApiBackend(api, replies));
        }
        paperApi.toggle(toggle);
        queue = null;
        if (toggle != null && procedure.enabled()) {
            startQueue(settings, messages, hiddenProxy);
        }
        getServer()
                .getPluginManager()
                .registerEvents(
                        new ModeratorListener(this, new ForbiddenModerators(server, api, settings.commands())), this);
        if (settings.checkUpdates()) {
            watchUpdates(messages);
        }
        commands.register(settings, messages, replies, checkLog, procedure, toggle, queue);
        if (settings.mode() == Settings.Mode.PROXY && toggle != null && procedure.enabled()) {
            requestHeld();
        }
    }

    private Procedure createProcedure(
            Settings settings, ProcedureSettings procedureSettings, Messages messages, PaperHoldingPlace place) {
        CheckDialog dialog = new CheckDialog(
                this, server, messages, procedureSettings.clientPage(), procedureSettings.confessButton());
        Procedure created = new Procedure(
                server, procedureSettings, settings.commands(), messages, events, checkLog, dialog, place);
        if (procedure != null) {
            created.takeOver(procedure);
        }
        return created;
    }

    // used: without what a hidden proxy turns off
    private void logPunishments(ProcedureSettings written, ProcedureSettings used, boolean hiddenProxy) {
        if (hiddenProxy
                && !written.quitCommandsBehindProxy()
                && !written.quitCommands().isEmpty()) {
            getSLF4JLogger()
                    .warn(
                            "This server is behind a proxy, but mode is standalone: a change of the server"
                                    + " ends the check like a quit, so quit-commands are off. Install the plugin on the proxy and set mode: proxy, or turn on quit-commands-behind-proxy");
        }
        getSLF4JLogger()
                .info(
                        "Punishment for a timeout: {}, for quitting during a check: {}",
                        used.timeoutCommands(),
                        used.quitCommands());
    }

    private void listen(
            Settings settings,
            ProcedureSettings procedureSettings,
            Messages messages,
            PaperHoldingPlace place,
            boolean standalone) {
        ProcedureListener listener = new ProcedureListener(
                this,
                server,
                procedure,
                place,
                messages,
                settings.procedure().allowedCommands(),
                standalone,
                ProcedureListener.broken(
                        procedureSettings, player -> connections != null && connections.brokenByClient(player)));
        getServer().getPluginManager().registerEvents(new OwnTeleports(place), this);
        getServer().getPluginManager().registerEvents(listener, this);
        if (settings.procedure().checkChat()) {
            getServer().getPluginManager().registerEvents(new CheckChatListener(this, server, procedure), this);
        }
    }

    private void watchUpdates(Messages messages) {
        UpdateWatch updates = new UpdateWatch(api, getSLF4JLogger());
        updates.refresh();
        server.repeat(UpdateWatch.REFRESH_SECONDS, updates::refresh);
        getServer()
                .getPluginManager()
                .registerEvents(new UpdateListener(new UpdateNotice(server, updates, messages)), this);
    }

    private void requestHeld() {
        HoldRequests requests = new HoldRequests(this, server, api);
        getServer().getPluginManager().registerEvents(requests, this);
        server.run(() -> getServer().getOnlinePlayers().forEach(requests::ask));
    }

    private void watchConnections(boolean behindProxy) {
        try {
            if (connections == null) {
                Connections created = new Connections();
                created.install();
                connections = created;
            }
            connections.setBehindProxy(behindProxy);
            getServer().getPluginManager().registerEvents(connections, this);
        } catch (LinkageError e) {
            getSLF4JLogger()
                    .warn(
                            "This server version does not show how a connection ended, killing the game is not a quit",
                            e);
        }
    }

    private void startQueue(Settings settings, Messages messages, boolean hiddenProxy) {
        PaperQueueMenu menu = new PaperQueueMenu(this, server);
        bungee = null;
        if (settings.mode() == Settings.Mode.STANDALONE) {
            bungee = new BungeeChannel(this, server, api, hiddenProxy);
            getServer().getMessenger().registerOutgoingPluginChannel(this, BungeeChannel.ID);
            getServer().getMessenger().registerIncomingPluginChannel(this, BungeeChannel.ID, bungee);
            getServer().getPluginManager().registerEvents(bungee, this);
            server.run(bungee::askName);
        }
        queue = new ModeratorQueue(
                server,
                api,
                messages,
                procedure,
                menu,
                (player, target) -> {
                    if (bungee == null) {
                        api.connect(player, target);
                    } else {
                        bungee.connect(((PaperPlayer) player).player(), target);
                    }
                },
                settings.procedure().queueBar());
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new QueueListener(this, queue), this);
    }

    private void updateQueue(QueueUpdate update) {
        if (queue != null) {
            queue.update(update);
        }
    }

    private void updateHeld(HoldUpdate update) {
        procedure.update(update);
        if (queue != null && update.link() == HoldUpdate.Link.REFUSED) {
            queue.refused();
        }
        if (bungee != null) {
            bungee.held(update);
        }
    }

    private void stop() {
        if (queue != null) {
            queue.stop();
            bungee = null;
        }
        commands.unregister();
        if (procedure != null) {
            procedure.stop();
        }
        site.stop();
    }
}
