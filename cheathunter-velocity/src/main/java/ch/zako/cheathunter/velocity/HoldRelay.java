package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

// a game server is reached only through a player on it, so it gets the checks of the players it has
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class HoldRelay {
    private static final int MAX_CREATORS = 1000;

    ProxyServer proxy;
    // a claim must not send an older list after a newer one
    ReentrantLock lock = new ReentrantLock();
    GameServers gameServers;
    QueueRelay queue;
    PlaceReports places;
    NetworkQuits quits = new NetworkQuits();

    @NonFinal
    List<HeldCheck> checks = List.of();

    // the backend may not know yet
    Set<UUID> released = new HashSet<>();

    // by player: the server that asked to hold them, a lobby without the procedure never does
    Map<UUID, String> holders = new HashMap<>();
    // by check, also after the player has left the network
    Map<UUID, String> servers = new HashMap<>();

    // by check: the server that has started it, also before the list names the check
    Map<UUID, String> creators = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, String> eldest) {
            return size() > MAX_CREATORS;
        }
    };

    // null: the backend has never sent a list
    @NonFinal
    HoldUpdate.Link link;

    // place: by check and server, tells the backend
    HoldRelay(ProxyServer proxy, BiFunction<UUID, String, CompletableFuture<Void>> place) {
        this.proxy = proxy;
        gameServers = new GameServers(proxy);
        queue = new QueueRelay(gameServers);
        places = new PlaceReports(place, lock);
    }

    void accept(HoldUpdate update) {
        lock.lock();
        try {
            if (update.link() == HoldUpdate.Link.UP) {
                list(update.checks());
            } else if (link != null && link != update.link()) {
                link = update.link();
                if (link == HoldUpdate.Link.REFUSED) {
                    refused();
                    return;
                }
                gameServers.sendAll(update);
            }
        } finally {
            lock.unlock();
        }
    }

    private void list(List<HeldCheck> next) {
        List<HeldCheck> before = checks;
        boolean everybody = link != HoldUpdate.Link.UP;
        List<UUID> ids = next.stream().map(HeldCheck::checkId).toList();
        released.retainAll(ids);
        servers.keySet().retainAll(ids);
        places.listed(ids);
        if (everybody) {
            places.clear();
        }
        checks = next;
        quits.forgetOld(this::held);
        link = HoldUpdate.Link.UP;
        for (Player player : proxy.getAllPlayers()) {
            List<HeldCheck> own = of(player, next);
            String holder = holders.get(player.getUniqueId());
            if (holder != null) {
                own.forEach(check -> servers.putIfAbsent(check.checkId(), holder));
            }
            if (everybody || !of(player, before).equals(own)) {
                tell(player);
            }
        }
    }

    // nobody can end the checks through the proxy any more
    void noKey() {
        lock.lock();
        try {
            link = HoldUpdate.Link.REFUSED;
            refused();
        } finally {
            lock.unlock();
        }
    }

    private void refused() {
        queue.clear();
        places.clear();
        proxy.getAllPlayers().forEach(this::tell);
    }

    // also after the player has left the network
    boolean holds(UUID check, String server) {
        lock.lock();
        try {
            return server.equals(servers.getOrDefault(check, creators.get(check)));
        } finally {
            lock.unlock();
        }
    }

    // null: nobody holds this player
    @Nullable String holder(UUID player) {
        lock.lock();
        try {
            return holders.get(player);
        } finally {
            lock.unlock();
        }
    }

    // false also for a check that this proxy does not know: it may have been restarted
    boolean foreign(UUID check, String server) {
        lock.lock();
        try {
            String owner = servers.getOrDefault(check, creators.get(check));
            return owner != null && !owner.equals(server);
        } finally {
            lock.unlock();
        }
    }

    // the player waits for any moderator of the network
    boolean queued(UUID check) {
        lock.lock();
        try {
            return checks.stream().anyMatch(held -> held.checkId().equals(check) && held.attention() != null);
        } finally {
            lock.unlock();
        }
    }

    // the server that asked frees a player of its own itself
    void released(UUID check, String asker) {
        lock.lock();
        try {
            released.add(check);
            showQueue();
            List<HeldCheck> ended =
                    checks.stream().filter(held -> held.checkId().equals(check)).toList();
            ended.forEach(quits::released);
            for (Player player : proxy.getAllPlayers()) {
                boolean elsewhere = !asker.equals(holders.get(player.getUniqueId()));
                if (elsewhere && ended.stream().anyMatch(held -> held.of(player.getUniqueId(), player.getUsername()))) {
                    tell(player);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    // the backend may give out a released check again
    void created(UUID check, String server) {
        lock.lock();
        try {
            released.remove(check);
            creators.put(check, server);
        } finally {
            lock.unlock();
        }
    }

    void claim(Player player, String server) {
        lock.lock();
        try {
            String last = holders.put(player.getUniqueId(), server);
            boolean arrived = last != null && !last.equals(server);
            for (HeldCheck check : of(player, checks)) {
                String before = servers.put(check.checkId(), server);
                if (before != null && !before.equals(server)) {
                    arrived = true;
                    gameServers.send(before, HoldUpdate.moved(player.getUniqueId()));
                }
            }
            tell(player, arrived, quits.remove(player.getUniqueId()));
            quits.from(server).forEach(id -> gameServers.send(server, HoldUpdate.quit(id)));
            if (queue.available()) {
                queue.show(List.of(server), released);
                places.tell(of(player, checks), server);
            }
        } finally {
            lock.unlock();
        }
    }

    void queue(QueueUpdate next) {
        lock.lock();
        try {
            if (queue.update(next)) {
                showQueue();
            }
            for (Player player : proxy.getAllPlayers()) {
                String server = holders.get(player.getUniqueId());
                if (server != null) {
                    places.tell(of(player, checks), server);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    private void showQueue() {
        queue.show(Set.copyOf(holders.values()), released);
    }

    // quit: also a kick by the proxy
    void left(Player player, boolean quit) {
        lock.lock();
        try {
            UUID id = player.getUniqueId();
            String server = holders.remove(id);
            if (queue.available() && server != null) {
                places.tell(of(player, checks), null);
            }
            quits.forgetOld(this::held);
            if (quit && server != null && link != HoldUpdate.Link.REFUSED) {
                quits.add(id, player.getUsername(), server);
                gameServers.send(server, HoldUpdate.quit(id));
            }
        } finally {
            lock.unlock();
        }
    }

    private boolean held(UUID player, String nick) {
        return !of(player, nick, checks).isEmpty();
    }

    private void tell(Player player) {
        tell(player, false, false);
    }

    private void tell(Player player, boolean arrived, boolean left) {
        ServerConnection server = player.getCurrentServer()
                .filter(current -> current.getServerInfo().getName().equals(holders.get(player.getUniqueId())))
                .orElse(null);
        if (server == null || link == null) {
            return;
        }
        HoldUpdate update = link == HoldUpdate.Link.REFUSED
                ? HoldUpdate.refused(player.getUniqueId())
                : new HoldUpdate(link, player.getUniqueId(), of(player, checks), arrived, left);
        server.sendPluginMessage(GameServers.CHANNEL, ProxyChannel.encode(update));
    }

    private List<HeldCheck> of(Player player, List<HeldCheck> checks) {
        return of(player.getUniqueId(), player.getUsername(), checks);
    }

    private List<HeldCheck> of(UUID player, String nick, List<HeldCheck> checks) {
        if (checks.isEmpty()) {
            return List.of();
        }
        return checks.stream()
                .filter(check -> !released.contains(check.checkId()))
                .filter(check -> check.of(player, nick))
                .toList();
    }
}
