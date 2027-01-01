package ch.zako.cheathunter.server.log;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvStorageTest {
    @TempDir
    Path directory;

    @Test
    void aNickNeitherBreaksTheTableNorBecomesAFormula() throws IOException {
        Path file = directory.resolve("checks.csv");
        LocalDateTime time = LocalDateTime.of(2026, 1, 2, 3, 4);
        UUID id = new UUID(0, 1);
        CheckRecord check = new CheckRecord(time, time, "=1+1", id, "a;\"b\"", id, true, "released", "page");
        new CsvStorage(file, "").write(check);
        // after a restart the header is not repeated
        new CsvStorage(file, "").write(check);

        String row = "2026-01-02 03:04:00;2026-01-02 03:04:00;;'=1+1;" + id + ";\"a;\"\"b\"\"\";" + id
                + ";true;released;page";
        assertEquals(
                List.of(
                        "\uFEFFstarted_at;finished_at;server;player;player_uuid;moderator;moderator_uuid;client_started;result;page",
                        row,
                        row),
                Files.readAllLines(file));
        assertEquals(List.of(new LoggedCheck("", check)), new CsvStorage(file, "").find("A;\"B\"", 1));
    }

    @Test
    void aNameWithALineBreakMakesNoSecondRecord() throws IOException {
        CsvStorage storage = new CsvStorage(directory.resolve("checks.csv"), "lobby");
        storage.write(check("Alex", "Mod\r\nforged", 1));
        assertEquals(List.of(new LoggedCheck("lobby", check("Alex", "Mod forged", 1))), storage.find("Alex", 2));
    }

    @Test
    void theLastChecksOfAPlayerOrAModeratorAreFound() throws IOException {
        Path file = directory.resolve("checks.csv");
        CsvStorage storage = new CsvStorage(file, "lobby");
        assertEquals(List.of(), storage.find("Alex", 2));
        storage.write(check("Alex", "Mod", 1));
        storage.write(check("Steve", "alex", 2));
        storage.write(check("Steve", "Mod", 3));
        storage.write(check("ALEX", "Mod", 4));
        Files.writeString(file, "edited by hand\r\n", StandardOpenOption.APPEND);

        assertEquals(
                List.of(
                        new LoggedCheck("lobby", check("Steve", "alex", 2)),
                        new LoggedCheck("lobby", check("ALEX", "Mod", 4))),
                storage.find("Alex", 2));
    }

    @Test
    void aLongPageIsCutToTheColumnOfMysql() {
        LocalDateTime time = LocalDateTime.of(2026, 1, 1, 0, 0);
        UUID id = new UUID(0, 1);
        CheckRecord check = new CheckRecord(time, time, "a", id, "b", id, true, "left", "p".repeat(300));
        assertEquals(255, check.page().length());
    }

    private static CheckRecord check(String player, String moderator, int hour) {
        LocalDateTime time = LocalDateTime.of(2026, 1, 2, hour, 4);
        return new CheckRecord(time, time, player, new UUID(0, 1), moderator, new UUID(0, 2), true, "left", "page");
    }
}
