package ch.zako.cheathunter.core.check;

import java.security.SecureRandom;
import java.util.Locale;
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

    ScheduledExecutorService timer;
    BackendEvents events;
    Consumer<OnlinePlayer> clientStarted;
    Logger logger;
    SecureRandom random = new SecureRandom();
    Map<String, OnlinePlayer> players = new ConcurrentHashMap<>();
    Map<UUID, Watched> watched = new ConcurrentHashMap<>();
    Map<UUID, Burst> bursts = new ConcurrentHashMap<>();

    public void clear() {
        watched.clear();
        bursts.clear();
    }

    public void online(OnlinePlayer player) {
        String key = key(player.nick());
        players.put(key, player);
        watched.forEach((check, w) -> {
            if (w.nick().equals(key)) {
                sendOnline(check, w, player);
            }
        });
    }

    public void offline(OnlinePlayer player) {
        String key = key(player.nick());
        // the same nick may already be back with a new connection
        if (!players.remove(key, player)) {
            return;
        }
        watched.forEach((check, w) -> {
            if (w.nick().equals(key)) {
                bursts.remove(check);
                events.playerOffline(check);
            }
        });
    }

    void watch(UUID check, String nick, String salt) {
        if (salt == null || salt.isBlank()) {
            throw new IllegalArgumentException("watch without salt");
        }
        Watched w = new Watched(key(nick), salt);
        watched.put(check, w);
        OnlinePlayer player = players.get(w.nick());
        if (player != null) {
            sendOnline(check, w, player);
        }
    }

    private void sendOnline(UUID check, Watched w, OnlinePlayer player) {
        events.playerOnline(check, player.server(), IpHash.of(w.salt(), player.address()));
    }

    void unwatch(UUID check) {
        watched.remove(check);
        bursts.remove(check);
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
        OnlinePlayer player = w == null ? null : players.get(w.nick());
        if (player == null) {
            return;
        }
        Burst burst = new Burst(check, player, slots, slotBytes);
        bursts.put(check, burst);
        burst.task = timer.scheduleAtFixedRate(burst, 0, slotMs, TimeUnit.MILLISECONDS);
        // a burst means that the player has started the program
        clientStarted.accept(player);
    }

    private static String key(String nick) {
        return nick.toLowerCase(Locale.ROOT);
    }

    private record Watched(String nick, String salt) {}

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
                bursts.remove(check, this);
                logger.warn("Traffic burst to {} failed", player.nick(), e);
            }
        }

        private void nextSlot() {
            if (bursts.get(check) != this) {
                cancel();
                return;
            }
            if (slot == 0) {
                events.burstStarted(check);
            }
            if (slot == slots.length()) {
                bursts.remove(check, this);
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
