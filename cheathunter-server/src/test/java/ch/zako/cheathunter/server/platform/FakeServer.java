package ch.zako.cheathunter.server.platform;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.slf4j.Logger;
import org.slf4j.helpers.MessageFormatter;

public class FakeServer implements GameServer {
    public final List<ServerPlayer> online = new ArrayList<>();
    public final List<String> consoleCommands = new ArrayList<>();
    // nick: who sees the bar of the queue
    public final Set<String> barViewers = new TreeSet<>();
    public String barText;
    public BossBar.Color barColor;
    public int barUpdates;
    public final Set<UUID> banned = new HashSet<>();
    public final Set<UUID> bannedAddresses = new HashSet<>();
    public final List<String> warnings = new ArrayList<>();
    public boolean bansUnknown;
    public boolean commandsFail;
    public boolean noSuchCommand;
    public int listed;
    private final List<Task> tasks = new ArrayList<>();
    private int now;
    private final Logger logger = (Logger) Proxy.newProxyInstance(
            Logger.class.getClassLoader(), new Class<?>[] {Logger.class}, (proxy, method, args) -> {
                if (method.getName().equals("warn")) {
                    Object[] values = args.length == 2 && args[1] instanceof Object[] many
                            ? many
                            : Arrays.copyOfRange(args, 1, args.length);
                    warnings.add(MessageFormatter.arrayFormat((String) args[0], values)
                            .getMessage());
                }
                return null;
            });

    public void pass(int seconds) {
        for (int i = 0; i < seconds; i++) {
            now++;
            for (Task task : List.copyOf(tasks)) {
                if (task.period() > 0 ? now % task.period() == 0 : task.at() == now) {
                    task.action().run();
                }
            }
        }
    }

    @Override
    public Logger logger() {
        return logger;
    }

    @Override
    public ServerPlayer player(UUID id) {
        return online.stream()
                .filter(player -> player.id().equals(id))
                .findFirst()
                .orElse(null);
    }

    @Override
    public ServerPlayer player(String nick) {
        return online.stream()
                .filter(player -> player.nick().equals(nick))
                .findFirst()
                .orElse(null);
    }

    @Override
    public List<ServerPlayer> players() {
        listed++;
        return online;
    }

    @Override
    public CompletableFuture<Boolean> banned(UUID id) {
        return bansUnknown
                ? CompletableFuture.failedFuture(new IllegalStateException("no database"))
                : CompletableFuture.completedFuture(banned.contains(id));
    }

    @Override
    public boolean addressBanned(ServerPlayer player) {
        return bannedAddresses.contains(player.id());
    }

    @Override
    public Sender console() {
        return new FakePlayer(0, "CONSOLE");
    }

    @Override
    public boolean runConsoleCommand(String command) {
        consoleCommands.add(command);
        if (commandsFail) {
            throw new IllegalStateException("broken");
        }
        return !noSuchCommand;
    }

    @Override
    public Bar createBar() {
        return new Bar() {
            @Override
            public void update(Component text, BossBar.Color color, double progress) {
                barUpdates++;
                barText = FakePlayer.plain(text);
                barColor = color;
            }

            @Override
            public void show(ServerPlayer player) {
                barViewers.add(player.nick());
            }

            @Override
            public void hide(ServerPlayer player) {
                barViewers.remove(player.nick());
            }

            @Override
            public void close() {
                barViewers.clear();
            }
        };
    }

    @Override
    public void run(Runnable task) {
        task.run();
    }

    @Override
    public void later(int seconds, Runnable task) {
        tasks.add(new Task(now + seconds, 0, task));
    }

    @Override
    public void repeat(int seconds, Runnable task) {
        tasks.add(new Task(0, seconds, task));
    }

    private record Task(int at, int period, Runnable action) {}
}
