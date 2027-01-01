package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.api.CheatHunterApi;
import ch.zako.cheathunter.api.CheatHunterProvider;
import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheatHunterEvents;
import ch.zako.cheathunter.core.CheatHunter;
import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.ResultWatch;
import ch.zako.cheathunter.core.backend.UpdateWatch;
import ch.zako.cheathunter.core.config.BackendSettings;
import ch.zako.cheathunter.core.config.YamlFiles;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import com.google.inject.Inject;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import jakarta.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurationNode;

@Plugin(
        id = "cheathunter",
        name = "CheatHunter",
        description = "Connects the network to CheatHunter",
        url = "https://cheathunter.ru")
@RequiredArgsConstructor(onConstructor_ = @Inject)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CheatHunterVelocity implements CheatHunterApi {
    ProxyServer proxy;
    Logger logger;

    @DataDirectory
    Path directory;

    EventBus events = new EventBus();
    BackendApi api = new BackendApi(this::call, events);
    ReentrantLock reloading = new ReentrantLock();

    Map<Player, QuitDetector> detectors = new ConcurrentHashMap<>();

    @NonFinal
    volatile boolean seesQuits = true;

    @NonFinal
    String language;

    @NonFinal
    HoldRelay holds;

    // null: turned off
    @NonFinal
    @Nullable ScheduledTask updates;

    // written last in start, so a thread that sees it also sees the language
    @NonFinal
    @Nullable volatile CheatHunter cheatHunter;

    @Subscribe
    public void onInit(ProxyInitializeEvent event) throws IOException {
        CheatHunterProvider.register(this);
        holds = new HoldRelay(proxy, this::tellPlace);
        ProxyTexts texts = new ProxyTexts(directory, () -> language);
        // without a key as well: otherwise clients reach the game servers through this channel
        proxy.getChannelRegistrar().register(GameServers.CHANNEL);
        proxy.getEventManager()
                .register(
                        this,
                        new PaperRequests(
                                new RequestHandler(() -> cheatHunter, holds, new GameServers(proxy), texts), logger));
        // game servers release their players themselves
        proxy.getScheduler()
                .buildTask(this, () -> api.results().tick(Runnable::run, uploaded -> {}, (check, earlier) -> {}))
                .repeat(ResultWatch.TICK_SECONDS, TimeUnit.SECONDS)
                .schedule();
        BrigadierCommand command = new ProxyCommand(texts, this::reload).build();
        CommandManager commands = proxy.getCommandManager();
        commands.register(commands.metaBuilder(command).plugin(this).build(), command);
        ConfigurationNode config = YamlFiles.read(directory, YamlFiles.CONFIG);
        start(config, BackendSettings.read(config));
    }

    // false: the new config is wrong, the old one stays in use
    private boolean reload() {
        reloading.lock();
        try {
            ConfigurationNode config = YamlFiles.read(directory, YamlFiles.CONFIG);
            BackendSettings settings = BackendSettings.read(config);
            stop();
            start(config, settings);
            logger.info("The config was reloaded");
            return true;
        } catch (IOException | RuntimeException e) {
            logger.warn("The config was not reloaded, the old one is still in use: {}", e.getMessage());
            return false;
        } finally {
            reloading.unlock();
        }
    }

    private void start(ConfigurationNode config, BackendSettings settings) {
        language = config.node("language").getString("").strip();
        if (settings.key().isEmpty()) {
            logger.warn("No server key in {}, CheatHunter is off", directory.resolve(YamlFiles.CONFIG));
            holds.noKey();
            return;
        }
        CheatHunter started = new CheatHunter(settings, logger, this::tellServer, holds::accept, holds::queue);
        cheatHunter = started;
        if (config.node("check-updates").getBoolean()) {
            updates = proxy.getScheduler()
                    .buildTask(this, new UpdateWatch(api, logger)::refresh)
                    .repeat(UpdateWatch.REFRESH_SECONDS, TimeUnit.SECONDS)
                    .schedule();
        }
        proxy.getAllPlayers().stream()
                .filter(player -> player.getCurrentServer().isPresent())
                .forEach(player -> started.checks().online(new VelocityPlayer(player)));
    }

    private void stop() {
        CheatHunter running = cheatHunter;
        if (running == null) {
            return;
        }
        cheatHunter = null;
        if (updates != null) {
            updates.cancel();
            updates = null;
        }
        running.stop();
    }

    private CompletableFuture<Void> tellPlace(UUID check, @Nullable String server) {
        return api.place(check, server).whenComplete((done, error) -> {
            if (error != null) {
                logger.debug("CheatHunter does not know where the player of {} is: {}", check, error.toString());
            }
        });
    }

    private void tellServer(PlatformPlayer started) {
        proxy.getPlayer(started.id())
                .flatMap(Player::getCurrentServer)
                .ifPresent(server -> server.sendPluginMessage(GameServers.CHANNEL, ProxyChannel.CLIENT_STARTED));
    }

    @Subscribe
    public void onConnected(ServerPostConnectEvent event) {
        CheatHunter running = cheatHunter;
        if (running != null) {
            running.checks().online(new VelocityPlayer(event.getPlayer()));
        }
    }

    @Subscribe
    public void onLogin(PostLoginEvent event) {
        if (!seesQuits) {
            return;
        }
        try {
            QuitDetector detector = QuitDetector.install(event.getPlayer());
            if (detector != null) {
                detectors.put(event.getPlayer(), detector);
            }
        } catch (RuntimeException | LinkageError e) {
            seesQuits = false;
            logger.warn("This Velocity version is not supported, quitting during a check is not punished", e);
        }
    }

    // the last word: another plugin may send the player to another server
    @Subscribe(order = PostOrder.LAST)
    public void onKickedFromServer(KickedFromServerEvent event) {
        QuitDetector detector = detectors.get(event.getPlayer());
        if (detector != null
                && event.getResult() instanceof KickedFromServerEvent.DisconnectPlayer
                && !ServerKick.isQuit(event, holds.holder(event.getPlayer().getUniqueId()))) {
            detector.closedByServer();
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        QuitDetector detector = detectors.remove(event.getPlayer());
        // a second login with the same nick was turned away, the player is still here
        if (proxy.getPlayer(event.getPlayer().getUniqueId()).isPresent()) {
            return;
        }
        // a proxy that stops kicks everybody
        holds.left(event.getPlayer(), detector != null && detector.quit() && !proxy.isShuttingDown());
        CheatHunter running = cheatHunter;
        if (running != null) {
            running.checks().offline(new VelocityPlayer(event.getPlayer()));
        }
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        CheatHunterProvider.unregister();
        stop();
    }

    @Override
    public CheatHunterEvents events() {
        return events;
    }

    @Override
    public Optional<PlatformPlayer> player(UUID id) {
        return proxy.getPlayer(id).map(VelocityPlayer::new);
    }

    @Override
    public Optional<PlatformPlayer> player(String nick) {
        return proxy.getPlayer(nick).map(VelocityPlayer::new);
    }

    @Override
    public CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, PlatformPlayer moderator) {
        return api.startCheck(online(player), online(moderator));
    }

    @Override
    public CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, Release release) {
        return api.startCheck(online(player), null);
    }

    private PlatformPlayer online(PlatformPlayer player) {
        return player(player.id()).orElseThrow(() -> new IllegalArgumentException(player.nick() + " is not online"));
    }

    private CompletableFuture<Reply> call(PlatformPlayer moderator, Action action, String body) {
        CheatHunter running = cheatHunter;
        return running == null
                ? CompletableFuture.failedFuture(new IllegalStateException("CheatHunter is off"))
                : running.call(moderator, action, language, body);
    }
}
