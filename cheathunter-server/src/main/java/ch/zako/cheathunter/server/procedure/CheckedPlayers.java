package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.server.platform.ServerPlayer;
import jakarta.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CheckedPlayers {
    // concurrent: the server asks from its own threads who may use the command
    Map<UUID, Checked> checked = new ConcurrentHashMap<>();

    // a player is checked now or not any more
    @NonFinal
    Consumer<UUID> changed = id -> {};

    void onChange(Consumer<UUID> listener) {
        changed = listener;
    }

    @Nullable Checked get(UUID id) {
        return checked.get(id);
    }

    boolean contains(UUID id) {
        return checked.containsKey(id);
    }

    void add(Checked check) {
        checked.put(check.player(), check);
        changed.accept(check.player());
    }

    @Nullable Checked update(UUID id, UnaryOperator<Checked> change) {
        return checked.computeIfPresent(id, (key, check) -> change.apply(check));
    }

    void remove(UUID id) {
        checked.remove(id).closeTimer();
        changed.accept(id);
    }

    void clear() {
        checked.clear();
    }

    // the action may release a player
    void forEach(Consumer<Checked> action) {
        List.copyOf(checked.values()).forEach(action);
    }

    @Nullable Checked byNick(String nick) {
        return find(check -> check.nick().equalsIgnoreCase(nick));
    }

    @Nullable Checked byCheck(UUID check) {
        return find(now -> now.id().equals(check));
    }

    @Nullable private Checked find(Predicate<Checked> wanted) {
        return checked.values().stream().filter(wanted).findFirst().orElse(null);
    }

    // null: meanwhile released, or another check has begun
    @Nullable Checked same(Checked check) {
        Checked now = checked.get(check.player());
        return now != null && now.id().equals(check.id()) ? now : null;
    }

    // null: meanwhile released, given a new timer or taken by a moderator
    @Nullable Checked sameTimer(Checked check) {
        Checked now = checked.get(check.player());
        return now != null && now.timer() == check.timer() ? now : null;
    }

    List<String> nicks() {
        return checked.values().stream().map(Checked::nick).toList();
    }

    boolean waitsForClient(UUID id) {
        Checked check = checked.get(id);
        return check != null && check.waitsForClient();
    }

    // null: meanwhile released, given more time, the client runs or a moderator was called
    @Nullable Checked stillExpired(Checked check) {
        Checked now = sameTimer(check);
        return now != null && !now.clientStarted() && now.timer().expired() ? now : null;
    }

    void hideTimers(ServerPlayer player) {
        checked.values().stream().map(Checked::timer).filter(Objects::nonNull).forEach(timer -> timer.hide(player));
    }
}
