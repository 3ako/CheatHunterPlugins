package ch.zako.cheathunter.server.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HelpTest {
    @Test
    void putsTheCommandItsArgumentsAndTheDescriptionInOneLine(@TempDir Path directory) throws Exception {
        Help help = Messages.load(directory, "ru").help();

        StringBuilder line = new StringBuilder();
        ComponentFlattener.textOnly()
                .flatten(help.usage("cheathunter time", help.time(), help.nick(), help.minutes()), line::append);

        assertEquals("/cheathunter time <ник> <±минуты>: изменить время", line.toString());
    }
}
