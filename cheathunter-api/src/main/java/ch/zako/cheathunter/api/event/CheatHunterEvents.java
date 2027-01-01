package ch.zako.cheathunter.api.event;

import java.util.function.Consumer;

public interface CheatHunterEvents {
    <E extends CheckEvent> Subscription subscribe(Class<E> type, int priority, Consumer<E> listener);

    default <E extends CheckEvent> Subscription subscribe(Class<E> type, Consumer<E> listener) {
        return subscribe(type, 0, listener);
    }
}
