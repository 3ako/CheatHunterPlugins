package ch.zako.cheathunter.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.spongepowered.configurate.ConfigurationNode;

class YamlFilesTest {
    @TempDir
    Path directory;

    @Test
    void anEmptyListIsNotReplacedByTheDefault() throws IOException {
        Files.writeString(directory.resolve(YamlFiles.CONFIG), "names: []\nsection:\n  names: []\n");
        ConfigurationNode config = YamlFiles.read(directory, YamlFiles.CONFIG);
        assertEquals(List.of(), config.node("names").getList(String.class));
        assertEquals(List.of(), config.node("section", "names").getList(String.class));
        assertEquals(List.of("default"), config.node("section", "other").getList(String.class));
    }

    @Test
    void aSectionWithoutAValueKeepsTheDefaults() throws IOException {
        Files.writeString(directory.resolve(YamlFiles.CONFIG), "section:\nunknown: []\n");
        ConfigurationNode config = YamlFiles.read(directory, YamlFiles.CONFIG);
        assertEquals(List.of("default"), config.node("section", "names").getList(String.class));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"section: []", "section: off", "names: {a: []}", "section: {names: {a: b}}", "key: [secret]"})
    void aSettingOfTheWrongKindIsRefused(String text) throws IOException {
        Files.writeString(directory.resolve(YamlFiles.CONFIG), text);
        IOException refusal = assertThrows(IOException.class, () -> YamlFiles.read(directory, YamlFiles.CONFIG));
        assertFalse(refusal.getMessage().contains("secret"));
    }
}
