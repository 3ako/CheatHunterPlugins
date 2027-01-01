package ch.zako.cheathunter.core.check;

import jakarta.annotation.Nullable;
import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ActiveChecks {
    private static final int CHUNK_BYTES = 4096;
    private static final int MAX_SLOTS = 120;
    private static final int MIN_SLOT_MS = 100;
    private static final int MAX_SLOT_MS = 5000;
    private static final int MAX_SLOT_BYTES = 64 * 1024;
    private static final int MAX_WATCHED = 1000;
    private static final int MAX_NICK = 64;
    private static final int MAX_SALT = 256;

    ScheduledExecutorService timer;
    BackendEvents events;
    Consumer<OnlinePlayer> clientStarted;
    Logger logger;
    SecureRandom random = new SecureRandom();
    Map<UUID, OnlinePlayer> players = new ConcurrentHashMap<>();
    Map<UUID, Watched> watched = new ConcurrentHashMap<>();
    // by player
    Map<UUID, Burst> bursts = new ConcurrentHashMap<>();

    public void clear() {
        watched.clear();
        bursts.clear();
    }

    public void online(OnlinePlayer player) {
        players.put(player.id(), player);
        watched.forEach((check, w) -> {
            if (w.player() == null ? w.nick().equalsIgnoreCase(player.nick()) : w.watches(player)) {
                sendOnline(check, w, player);
            }
        });
    }

    public void offline(OnlinePlayer player) {
        // the same player may already be back with a new connection
        if (!players.remove(player.id(), player)) {
            return;
        }
        bursts.remove(player.id());
        watched.forEach((check, w) -> {
            if (w.watches(player)) {
                events.playerOffline(check);
            }
        });
    }

    void watch(UUID check, String nick, String salt) {
        if (salt == null || salt.isBlank()) {
            throw new IllegalArgumentException("watch without salt");
        }
        if (nick.length() > MAX_NICK || salt.length() > MAX_SALT) {
            throw new IllegalArgumentException("watch is out of limits");
        }
        if (watched.size() >= MAX_WATCHED && !watched.containsKey(check)) {
            throw new IllegalStateException("too many watched players");
        }
        Watched w = new Watched(nick, salt, null);
        watched.put(check, w);
        OnlinePlayer player = byNick(nick);
        if (player != null) {
            sendOnline(check, w, player);
        }
    }

    // offline-mode lets in two nicks that differ only in case
    @Nullable private OnlinePlayer byNick(String nick) {
        OnlinePlayer similar = null;
        for (OnlinePlayer player : players.values()) {
            if (player.nick().equals(nick)) {
                return player;
            }
            if (player.nick().equalsIgnoreCase(nick)) {
                similar = player;
            }
        }
        return similar;
    }

    private void sendOnline(UUID check, Watched w, OnlinePlayer player) {
        // from now on only this player: a similar nick does not take over the check
        watched.replace(check, w, new Watched(w.nick(), w.salt(), player.id()));
        events.playerOnline(check, player.server(), IpHash.of(w.salt(), player.address()));
    }

    void unwatch(UUID check) {
        watched.remove(check);
        bursts.values().removeIf(burst -> burst.check.equals(check));
    }

    void burst(UUID check, String slots, int slotMs, int slotBytes) {
        if (!slots.matches("[01]{1," + MAX_SLOTS + "}")
                || slotMs < MIN_SLOT_MS
                || slotMs > MAX_SLOT_MS
                || slotBytes < 1
                || slotBytes > MAX_SLOT_BYTES) {
            throw new IllegalArgumentException("burst is out of limits");
        }
        Watched w = watched.get(check);
        OnlinePlayer player = w == null || w.player() == null ? null : players.get(w.player());
        if (player == null) {
            return;
        }
        Burst burst = new Burst(check, player, slots, slotBytes);
        Burst old = bursts.put(player.id(), burst);
        if (old != null) {
            old.cancel();
        }
        // not at once: many bursts in a row would send a slot each
        burst.task = timer.scheduleAtFixedRate(burst, old == null ? 0 : slotMs, slotMs, TimeUnit.MILLISECONDS);
        // a burst means that the player has started the program
        clientStarted.accept(player);
    }

    // player null: has not been online yet
    private record Watched(
            String nick, String salt, @Nullable UUID player) {
        boolean watches(OnlinePlayer online) {
            return online.id().equals(player);
        }
    }

    @RequiredArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    private class Burst implements Runnable {
        UUID check;
        OnlinePlayer player;
        String slots;
        int slotBytes;

        @NonFinal
        int slot;

        @NonFinal
        volatile ScheduledFuture<?> task;

        @Override
        public void run() {
            try {
                nextSlot();
            } catch (Exception e) {
                bursts.remove(player.id(), this);
                logger.warn("Traffic burst to {} failed", player.nick(), e);
            }
        }

        private void nextSlot() {
            if (bursts.get(player.id()) != this) {
                cancel();
                return;
            }
            if (slot == 0) {
                events.burstStarted(check);
            }
            if (slot == slots.length()) {
                bursts.remove(player.id(), this);
                events.burstFinished(check);
                return;
            }
            if (slots.charAt(slot++) == '1') {
                sendJunk();
            }
        }

        private void cancel() {
            // null only while burst() is still storing it, the next run cancels then
            if (task != null) {
                task.cancel(false);
            }
        }

        private void sendJunk() {
            for (int left = slotBytes; left > 0; left -= CHUNK_BYTES) {
                byte[] junk = new byte[Math.min(left, CHUNK_BYTES)];
                random.nextBytes(junk);
                player.sendJunk(junk);
            }
        }
    }
}
