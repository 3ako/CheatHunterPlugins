package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.brigadier.CommandDispatcher;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.permission.Tristate;
import com.velocitypowered.api.proxy.ProxyServer;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.audience.MessageType;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

class ReloadTest {
    private final CommandDispatcher<CommandSource> dispatcher = new CommandDispatcher<>();
    private final List<Component> received = new ArrayList<>();
    private final List<String> log = new ArrayList<>();
    private int starts;
    private int failures;

    @Test
    void theOldConfigGoesOnIfTheNewOneDoesNotStart(@TempDir Path directory) throws Exception {
        CheatHunterVelocity plugin = new CheatHunterVelocity(fake(ProxyServer.class), logger(), directory);
        write(directory, "en");
        plugin.onInit(new ProxyInitializeEvent());
        try {
            write(directory, "ru");
            failures = 1;
            reload();
            assertEquals(3, starts);
            assertEquals(List.of("warn CheatHunter did not start with the new config, going back to the old one"), log);
            assertEquals(List.of(text(directory, "en", "reload-failed")), received);

            log.clear();
            failures = 2;
            reload();
            assertEquals("error CheatHunter did not start with the old config either and is off", log.get(1));

            reload();
            assertEquals(text(directory, "ru", "reloaded"), received.get(2));
        } finally {
            plugin.onShutdown(null);
        }
    }

    @Test
    void aWrongConfigStopsNothing(@TempDir Path directory) throws Exception {
        CheatHunterVelocity plugin = new CheatHunterVelocity(fake(ProxyServer.class), logger(), directory);
        write(directory, "en");
        plugin.onInit(new ProxyInitializeEvent());
        try {
            Files.writeString(directory.resolve("config.yml"), "url: http://127.0.0.1:1\nkey: k\n");
            reload();
            assertEquals(1, starts);
            assertEquals(List.of(text(directory, "en", "reload-failed")), received);
        } finally {
            plugin.onShutdown(null);
        }
    }

    private static void write(Path directory, String language) throws Exception {
        Files.writeString(
                directory.resolve("config.yml"),
                "url: https://127.0.0.1:1\nkey: k\nlanguage: " + language + "\ncheck-updates: false\n");
    }

    private static Component text(Path directory, String language, String text) {
        return MiniMessage.miniMessage().deserialize(new ProxyTexts(directory, () -> language).plain(text));
    }

    private void reload() throws Exception {
        dispatcher.execute("chvelocity reload", new CommandSource() {
            @Override
            public Tristate getPermissionValue(String permission) {
                return Tristate.TRUE;
            }

            @Override
            public void sendMessage(Identity source, Component message, MessageType type) {
                received.add(message);
            }
        });
    }

    // the connection to the site writes from its own thread
    private Logger logger() {
        return (Logger) Proxy.newProxyInstance(
                Logger.class.getClassLoader(), new Class<?>[] {Logger.class}, (proxy, method, arguments) -> {
                    if (arguments != null && String.valueOf(arguments[0]).startsWith("CheatHunter did not start")) {
                        log.add(method.getName() + " " + arguments[0]);
                    }
                    return null;
                });
    }

    private <T> T fake(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> {
                    if (method.getName().equals("getAllPlayers")) {
                        starts++;
                        if (failures-- > 0) {
                            throw new IllegalStateException("broken");
                        }
                        return List.of();
                    }
                    if (arguments != null && arguments[arguments.length - 1] instanceof BrigadierCommand command) {
                        dispatcher.getRoot().addChild(command.getNode());
                    }
                    return method.getReturnType().isInterface() ? fake(method.getReturnType()) : null;
                }));
    }
}
