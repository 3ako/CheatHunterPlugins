package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.permission.Tristate;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.audience.MessageType;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProxyCommandTest {
    private final List<Component> received = new ArrayList<>();
    private int reloads;

    @Test
    void onlyWhoMayReloadReloads(@TempDir Path directory) throws CommandSyntaxException {
        CommandDispatcher<CommandSource> dispatcher = new CommandDispatcher<>();
        dispatcher
                .getRoot()
                .addChild(new ProxyCommand(new ProxyTexts(directory, () -> "en"), () -> ++reloads > 0)
                        .build()
                        .getNode());

        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("chvelocity reload", source(false)));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("chvelocity other", source(true)));
        dispatcher.execute("chvelocity", source(true));
        assertEquals(0, reloads);
        dispatcher.execute("chvelocity reload", source(true));
        assertEquals(1, reloads);
        assertEquals(2, received.size());
        assertTrue(!received.get(0).equals(received.get(1)));
    }

    private CommandSource source(boolean allowed) {
        return new CommandSource() {
            @Override
            public Tristate getPermissionValue(String permission) {
                return Tristate.fromBoolean(allowed && permission.equals("cheathunter.reload"));
            }

            @Override
            public void sendMessage(Identity source, Component message, MessageType type) {
                received.add(message);
            }
        };
    }
}
