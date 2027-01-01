package ch.zako.cheathunter.core.event;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.event.CheatHunterEvents;
import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.api.event.CheckEvent;
import ch.zako.cheathunter.api.event.CheckQuitEvent;
import ch.zako.cheathunter.api.event.CheckResultEvent;
import ch.zako.cheathunter.api.event.CheckStartEvent;
import ch.zako.cheathunter.api.event.ConfessEvent;
import ch.zako.cheathunter.api.event.Subscription;
import jakarta.annotation.Nullable;
import java.lang.System.Logger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

public class EventBus implements CheatHunterEvents {
    private static final Logger LOGGER = System.getLogger(EventBus.class.getName());

    private final Map<Class<?>, List<Listener<?>>> listeners = new ConcurrentHashMap<>();

    @Override
    public <E extends CheckEvent> Subscription subscribe(Class<E> type, int priority, Consumer<E> listener) {
        Listener<E> entry = new Listener<>(priority, listener);
        listeners.compute(type, (t, list) -> {
            List<Listener<?>> next = list == null ? new ArrayList<>() : new ArrayList<>(list);
            next.add(entry);
            next.sort(Comparator.<Listener<?>>comparingInt(Listener::priority).reversed());
            return next;
        });
        return () -> listeners.computeIfPresent(type, (t, list) -> {
            List<Listener<?>> next = new ArrayList<>(list);
            next.remove(entry);
            return next.isEmpty() ? null : next;
        });
    }

    public boolean fireStart(PlatformPlayer player, @Nullable PlatformPlayer moderator) {
        Start event = new Start(player, moderator);
        fire(CheckStartEvent.class, event);
        return !event.cancelled();
    }

    public void fireEnd(
            PlatformPlayer player,
            @Nullable PlatformPlayer moderator,
            CheckEndEvent.Reason reason,
            @Nullable String earlierUrl) {
        fire(CheckEndEvent.class, new End(player, moderator, reason, earlierUrl));
    }

    public void fireConfess(PlatformPlayer player, PlatformPlayer moderator) {
        fire(ConfessEvent.class, new Confess(player, moderator));
    }

    public void fireQuit(PlatformPlayer player) {
        fire(CheckQuitEvent.class, new Quit(player));
    }

    public void fireResult(
            UUID id,
            PlatformPlayer player,
            @Nullable PlatformPlayer moderator,
            CheckResultEvent.Verdict verdict,
            String url,
            @Nullable String earlierUrl) {
        fire(CheckResultEvent.class, new Result(id, player, moderator, verdict, url, earlierUrl));
    }

    @SuppressWarnings("unchecked")
    private <E extends CheckEvent> void fire(Class<E> type, E event) {
        List<Listener<?>> list = listeners.get(type);
        if (list == null) {
            return;
        }
        for (Listener<?> entry : list) {
            try {
                ((Consumer<E>) entry.listener()).accept(event);
            } catch (RuntimeException e) {
                LOGGER.log(Logger.Level.WARNING, "A " + type.getSimpleName() + " listener failed", e);
            }
        }
    }

    private record Listener<E extends CheckEvent>(int priority, Consumer<E> listener) {}

    @Getter
    @Accessors(fluent = true)
    @RequiredArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    private static class Start implements CheckStartEvent {
        PlatformPlayer player;

        @Nullable PlatformPlayer moderator;

        @NonFinal
        boolean cancelled;

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    private record End(
            PlatformPlayer player,
            @Nullable PlatformPlayer moderator,
            CheckEndEvent.Reason reason,
            @Nullable String earlierUrl)
            implements CheckEndEvent {}

    private record Confess(PlatformPlayer player, PlatformPlayer moderator) implements ConfessEvent {}

    private record Result(
            UUID id,
            PlatformPlayer player,
            @Nullable PlatformPlayer moderator,
            CheckResultEvent.Verdict verdict,
            String url,
            @Nullable String earlierUrl)
            implements CheckResultEvent {}

    private record Quit(PlatformPlayer player) implements CheckQuitEvent {}
}
