package ch.zako.cheathunter.paper.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.api.event.CheckResultEvent.Verdict;
import ch.zako.cheathunter.core.event.EventBus;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.Place;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.CheckWindow;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.procedure.Procedure;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BlockedCommandTest {
    private static final UUID ID = new UUID(0, 1);

    private final List<String> calls = new ArrayList<>();
    private int sent;
    private boolean moderator;
    private Procedure procedure;
    private ProcedureListener listener;

    @BeforeEach
    void start(@TempDir Path directory) throws IOException {
        ProcedureSettings settings = new ProcedureSettings(
                true,
                true,
                Set.of(),
                new Place("", 0, 0, 0, 0, 0),
                "",
                0,
                false,
                false,
                0,
                0,
                0,
                List.of(),
                List.of(),
                false,
                0,
                true,
                false,
                List.of(),
                "",
                "page");
        Messages messages = Messages.load(directory, "en");
        procedure = new Procedure(
                fake(GameServer.class),
                settings,
                List.of("c"),
                messages,
                new EventBus(),
                null,
                fake(CheckWindow.class),
                null);
        listener = new ProcedureListener(null, null, procedure, null, messages, Set.of("msg"), true, player -> false);
    }

    @Test
    void aCommandCancelledByAnotherPluginIsNotOurs() {
        PlayerCommandPreprocessEvent event = command("/home");
        event.setCancelled(true);
        calls.clear();
        listener.onCommand(event);
        assertEquals(List.of("getUniqueId"), calls);
        assertTrue(event.isCancelled());
        assertEquals(0, sent);
    }

    @Test
    void chatIsTakenOnlyFromACheckedPlayerWhoIsNotAModerator() {
        assertEquals(List.of(false, true, 0), List.of(taken(false), taken(true), shown()));
        check();
        assertEquals(List.of(true, true, 2), List.of(taken(false), taken(true), shown()));
        moderator = true;
        assertEquals(List.of(false, 0), List.of(taken(false), shown()));
    }

    @Test
    void aCheckedPlayerUsesOnlyTheAllowedOnes() {
        check();
        assertEquals(List.of(true, false), List.of(blocked("/home"), blocked("/msg Mod hi")));
        assertEquals(1, sent);
    }

    private void check() {
        procedure.start(
                new Started(new UUID(0, 9), "CODE", false, "url", null), ID, "Alex", null, Release.BY_MODERATOR, false);
        calls.clear();
    }

    private boolean taken(boolean muted) {
        AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(true, fake(Player.class), "hi", Set.of());
        event.setCancelled(muted);
        new CheckChatListener(null, fake(GameServer.class), procedure).onChat(event);
        return event.isCancelled();
    }

    private int shown() {
        int runs = Collections.frequency(calls, "run");
        calls.clear();
        return runs;
    }

    private boolean blocked(String text) {
        PlayerCommandPreprocessEvent event = command(text);
        listener.onCommand(event);
        return event.isCancelled();
    }

    private PlayerCommandPreprocessEvent command(String text) {
        return new PlayerCommandPreprocessEvent(fake(Player.class), text, Set.of());
    }

    private <T> T fake(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> {
                    calls.add(method.getName());
                    if (method.getName().equals("getUniqueId")) {
                        return ID;
                    }
                    if (method.getName().equals("hasPermission")) {
                        return moderator;
                    }
                    if (method.getName().equals("spigot")) {
                        return new Player.Spigot() {
                            @Override
                            public void sendMessage(BaseComponent... message) {
                                sent++;
                            }
                        };
                    }
                    if (method.getReturnType() == List.class) {
                        return List.of();
                    }
                    return method.getReturnType() == boolean.class ? false : null;
                }));
    }

    private record Started(UUID id, String code, boolean repeated, String url, CompletableFuture<Verdict> verdict)
            implements StartedCheck {}
}
