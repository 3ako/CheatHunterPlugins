package ch.zako.cheathunter.core.check;

import ch.zako.cheathunter.core.backend.BackendLink;
import com.google.gson.JsonParser;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.helpers.NOPLogger;

class Fixture {
    static final UUID FIRST = new UUID(0, 1);
    static final UUID SECOND = new UUID(0, 2);

    final List<String> sent = new ArrayList<>();
    final List<OnlinePlayer> started = new ArrayList<>();
    final List<Scheduled> scheduled = new ArrayList<>();

    private final BackendLink link = new BackendLink(null, null, null, null) {
        @Override
        public void send(String message) {
            sent.add(message);
        }
    };

    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1) {
        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long delay, long period, TimeUnit unit) {
            ScheduledFuture<?> future = schedule(() -> {}, 1, TimeUnit.DAYS);
            scheduled.add(new Scheduled(task, unit.toMillis(delay), unit.toMillis(period), future));
            return future;
        }
    };

    final ActiveChecks checks = new ActiveChecks(timer, new BackendEvents(link), started::add, NOPLogger.NOP_LOGGER);

    List<String> events() {
        return sent.stream()
                .map(text -> JsonParser.parseString(text).getAsJsonObject())
                .map(json -> json.get("type").getAsString() + " "
                        + UUID.fromString(json.get("checkId").getAsString()).getLeastSignificantBits())
                .toList();
    }

    record Scheduled(Runnable task, long delayMillis, long periodMillis, ScheduledFuture<?> future) {
        void tick(int times) {
            for (int i = 0; i < times; i++) {
                task.run();
            }
        }
    }

    static class Player implements OnlinePlayer {
        private final String nick;
        final List<Integer> junk = new ArrayList<>();

        Player(String nick) {
            this.nick = nick;
        }

        @Override
        public UUID id() {
            return UUID.nameUUIDFromBytes(nick.getBytes());
        }

        @Override
        public String nick() {
            return nick;
        }

        @Override
        public String server() {
            return "lobby";
        }

        @Override
        public InetSocketAddress address() {
            return new InetSocketAddress("1.2.3.4", 1000);
        }

        @Override
        public void sendJunk(byte[] bytes) {
            junk.add(bytes.length);
        }
    }
}
