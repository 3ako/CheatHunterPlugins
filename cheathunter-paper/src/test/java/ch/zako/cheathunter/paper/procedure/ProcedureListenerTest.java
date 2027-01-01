package ch.zako.cheathunter.paper.procedure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.server.config.ProcedureSettings;
import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import org.junit.jupiter.api.Test;

class ProcedureListenerTest {
    @Test
    void onlyAClientThatIsGoneHasQuit() {
        assertTrue(ProcedureListener.quit(QuitReason.DISCONNECTED, null, false));
        assertTrue(ProcedureListener.quit(QuitReason.TIMED_OUT, null, false));
        assertTrue(ProcedureListener.quit(QuitReason.KICKED, "Timed out", false));
        assertFalse(ProcedureListener.quit(QuitReason.KICKED, "spam", false));
        assertTrue(ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null, true));
        assertFalse(ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null, false));
    }

    @Test
    void behindAHiddenProxyABrokenConnectionIsAQuitOnlyWhenTurnedOn() {
        assertTrue(brokenIsQuit(true));
        assertFalse(brokenIsQuit(false));
    }

    private static boolean brokenIsQuit(boolean turnedOn) {
        ProcedureSettings settings = new Gson()
                .fromJson("{'quitCommandsBehindProxy':" + turnedOn + "}", ProcedureSettings.class)
                .behindProxy(true);
        boolean broken = ProcedureListener.broken(settings, player -> false).test(new UUID(0, 1));
        return ProcedureListener.quit(QuitReason.ERRONEOUS_STATE, null, broken);
    }

    @Test
    void onlyACommandThePlayerMayRunCounts() {
        assertTrue(ProcedureListener.mayRun(player(true), "/ban Alex"));
        assertFalse(ProcedureListener.mayRun(player(false), "/ban Alex"));
        assertFalse(ProcedureListener.mayRun(player(true), "/tempban Alex"));
    }

    private static Player player(boolean allowed) {
        Command ban = new Command("ban") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] arguments) {
                return true;
            }

            @Override
            public boolean testPermissionSilent(CommandSender sender) {
                return allowed;
            }
        };
        CommandMap commands = fake(CommandMap.class, arguments -> arguments[0].equals("ban") ? ban : null);
        Server server = fake(Server.class, arguments -> commands);
        return fake(Player.class, arguments -> server);
    }

    private static <T> T fake(Class<T> type, Function<Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> answer.apply(arguments)));
    }

    @Test
    void behindAProxyThisServerTellsWhyItEndedTheConnection() {
        assertEquals("spam", ProcedureListener.kickReason(QuitReason.KICKED, "spam", false, false));
        assertEquals("Timed out", ProcedureListener.kickReason(QuitReason.KICKED, "Timed out", false, false));
        assertEquals("Bad packet", ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, true, false));
        assertNull(ProcedureListener.kickReason(QuitReason.ERRONEOUS_STATE, null, false, false), "the proxy crashed");
        assertNull(ProcedureListener.kickReason(QuitReason.DISCONNECTED, null, false, false), "maybe another server");
    }
}
