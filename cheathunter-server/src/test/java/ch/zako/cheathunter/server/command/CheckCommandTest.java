package ch.zako.cheathunter.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.zako.cheathunter.server.platform.FakePlayer;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

class CheckCommandTest {
    private final CheckCommand command =
            new CheckCommand(null, null, List.of(new Named("take", "check"), new Named("time", "admin")));

    @Test
    void suggestsOnlyWhatIsAllowedAndStartsAsTyped() {
        Sender moderator = new FakePlayer(1, "Mod", "check");
        assertEquals(List.of("take"), command.complete(moderator, List.of("T")));
        assertEquals(List.of(), command.complete(moderator, List.of("x")));
        assertEquals(List.of("Alex"), command.complete(moderator, List.of("take", "a")));
        assertEquals(List.of(), command.complete(moderator, List.of("time", "a")));
        assertEquals(List.of(), command.complete(moderator, List.of("take", "Alex", "a")));
    }

    private record Named(String name, String permission) implements Subcommand {
        @Override
        public Component usage(String command) {
            return Component.empty();
        }

        @Override
        public List<String> complete() {
            return List.of("Alex", "Steve");
        }

        @Override
        public boolean execute(ServerPlayer moderator, List<String> arguments) {
            return true;
        }
    }
}
