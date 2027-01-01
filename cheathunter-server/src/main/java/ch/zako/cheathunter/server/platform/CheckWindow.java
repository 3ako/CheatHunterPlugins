package ch.zako.cheathunter.server.platform;

import jakarta.annotation.Nullable;
import java.util.function.Consumer;

public interface CheckWindow {
    // onCall, onConfess null: no such button
    void show(
            ServerPlayer player,
            String code,
            @Nullable Consumer<ServerPlayer> onCall,
            @Nullable Consumer<ServerPlayer> onConfess,
            Consumer<ServerPlayer> onBack);

    void close(ServerPlayer player);

    void onWalk(Consumer<ServerPlayer> action);
}
