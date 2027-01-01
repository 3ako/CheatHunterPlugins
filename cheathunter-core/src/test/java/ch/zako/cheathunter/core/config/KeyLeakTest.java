package ch.zako.cheathunter.core.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeyLeakTest {
    @TempDir
    Path directory;

    @Test
    void theSettingsDoNotPrintTheKey() {
        String text = new BackendSettings(URI.create("https://localhost"), "FAKEKEY", null).toString();
        assertFalse(text.contains("FAKE"), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"FAKEKEY", "'FAKEKEY", "FAKEKEY: x", "FAKEKEY\u0416", "FAKE KEY", "\"FAKEKEY\\n1\""})
    void aBrokenKeyStaysOutOfTheLog(String key) throws IOException {
        Files.writeString(directory.resolve(YamlFiles.CONFIG), "url: https://localhost\nkey: " + key + "\nmode: x\n");
        IOException error = assertThrows(
                IOException.class, () -> BackendSettings.read(YamlFiles.read(directory, YamlFiles.CONFIG)));
        StringWriter log = new StringWriter();
        error.printStackTrace(new PrintWriter(log));
        assertFalse(log.toString().contains("FAKE"), log.toString());
        assertTrue(log.toString().contains(YamlFiles.CONFIG), log.toString());
    }
}
