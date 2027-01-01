package ch.zako.cheathunter.paper.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.config.Place;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;

class OwnTeleportTest {
    private static final UUID ID = new UUID(0, 1);

    private final World home = world("home");
    private final World jail = world("jail");
    private final Map<Object, Object> saved = new HashMap<>();
    private final Server server = fake(Server.class, Map.of("getWorld", a -> a[0].equals("jail") ? jail : home));
    private final Plugin plugin = fake(
            Plugin.class,
            Map.of(
                    "getName", a -> "CheatHunter",
                    "getServer", a -> server,
                    "isEnabled", a -> true,
                    "getSLF4JLogger", a -> LoggerFactory.getLogger("test")));
    private final PersistentDataContainer data = fake(
            PersistentDataContainer.class,
            Map.of(
                    "has", a -> saved.containsKey(a[0]),
                    "get", a -> saved.get(a[0]),
                    "set", a -> saved.put(a[0], a[2]),
                    "remove", a -> saved.remove(a[0])));
    private Location at = new Location(home, 10, 60, 10);
    private CompletableFuture<Boolean> slow;
    private final Player player = fake(
            Player.class,
            Map.of(
                    "getUniqueId", a -> ID,
                    "getName", a -> "Alex",
                    "isDead", a -> false,
                    "isOnline", a -> true,
                    "leaveVehicle", a -> false,
                    "getLocation", a -> at.clone(),
                    "getPersistentDataContainer", a -> data,
                    "teleportAsync",
                            a -> slow != null ? slow : CompletableFuture.completedFuture(teleport((Location) a[0]))));
    private final PaperPlayer held = new PaperPlayer(plugin, player);
    private final PaperHoldingPlace place = new PaperHoldingPlace(plugin, settings());
    private final ProcedureListener listener =
            new ProcedureListener(plugin, null, null, place, null, Set.of(), true, id -> false);

    @AfterEach
    void unregister() {
        PlayerTeleportEvent.getHandlerList().unregister(plugin);
    }

    @ParameterizedTest
    @EnumSource(names = {"LOWEST", "LOW", "NORMAL", "HIGH"})
    void aCancelledTeleportThereAndBackStillHappens(EventPriority priority) {
        other(priority, event -> event.setCancelled(true));
        registerOurs();
        assertTrue(place.takeAway(held).join());
        assertEquals(new Location(jail, 1, 2, 3), at);
        place.giveBack(held);
        assertEquals(new Location(home, 10, 60, 10), at);
        assertFalse(place.canGiveBack(held));
    }

    @Test
    void aPlaceChangedByAnotherPluginIsOursAgain() {
        registerOurs();
        other(EventPriority.HIGH, event -> event.setTo(new Location(home, 0, 0, 0)));
        place.takeAway(held).join();
        assertEquals(new Location(jail, 1, 2, 3), at);
    }

    @Test
    void aTeleportOfAnotherPluginStaysCancelled() {
        registerOurs();
        other(EventPriority.NORMAL, event -> event.setCancelled(true));
        assertFalse(teleport(new Location(jail, 100, 2, 3)));
        slow = new CompletableFuture<>();
        place.takeAway(held);
        assertFalse(teleport(new Location(jail, 100, 2, 3)));
        assertTrue(teleport(new Location(jail, 1, 2, 3)));
    }

    @Test
    void aFailedReturnKeepsThePlace() {
        registerOurs();
        place.takeAway(held).join();
        slow = CompletableFuture.completedFuture(false);
        place.giveBack(held);
        assertTrue(place.canGiveBack(held));
        slow = CompletableFuture.failedFuture(new IllegalStateException());
        place.giveBack(held);
        assertTrue(place.canGiveBack(held));
        slow = null;
        place.giveBack(held);
        assertEquals(new Location(home, 10, 60, 10), at);
        assertFalse(place.canGiveBack(held));
    }

    @Test
    void aReturnOvertakenByANewCheckKeepsThePlace() {
        registerOurs();
        place.takeAway(held).join();
        CompletableFuture<Boolean> back = new CompletableFuture<>();
        slow = back;
        place.giveBack(held);
        slow = null;
        place.takeAway(held).join();
        back.complete(true);
        assertTrue(place.canGiveBack(held));
    }

    private boolean teleport(Location to) {
        PlayerTeleportEvent event = new PlayerTeleportEvent(player, at, to.clone(), TeleportCause.PLUGIN);
        for (RegisteredListener registered : event.getHandlers().getRegisteredListeners()) {
            try {
                registered.callEvent(event);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
        if (!event.isCancelled()) {
            at = event.getTo();
        }
        return !event.isCancelled();
    }

    private void other(EventPriority priority, Consumer<PlayerTeleportEvent> action) {
        PlayerTeleportEvent.getHandlerList()
                .register(new RegisteredListener(
                        new Listener() {},
                        (self, event) -> action.accept((PlayerTeleportEvent) event),
                        priority,
                        plugin,
                        false));
    }

    // as Paper reads the annotations
    private void registerOurs() {
        register(listener);
        register(new OwnTeleports(place));
    }

    private void register(Listener listener) {
        for (Method method : listener.getClass().getDeclaredMethods()) {
            EventHandler handler = method.getAnnotation(EventHandler.class);
            if (handler != null && method.getParameterTypes()[0] == PlayerTeleportEvent.class) {
                PlayerTeleportEvent.getHandlerList()
                        .register(new RegisteredListener(
                                listener,
                                (self, event) -> {
                                    try {
                                        method.invoke(self, event);
                                    } catch (ReflectiveOperationException e) {
                                        throw new AssertionError(e);
                                    }
                                },
                                handler.priority(),
                                plugin,
                                handler.ignoreCancelled()));
            }
        }
    }

    private static ProcedureSettings settings() {
        return new ProcedureSettings(
                true,
                true,
                Set.of(),
                new Place("jail", 1, 2, 3, 0, 0),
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
                false,
                false,
                List.of(),
                "",
                "");
    }

    private static World world(String name) {
        return fake(World.class, Map.of("getName", a -> name));
    }

    private static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> type.getSimpleName();
                    default -> answers.getOrDefault(method.getName(), a -> null).apply(arguments);
                }));
    }
}
