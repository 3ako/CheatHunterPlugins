package ch.zako.cheathunter.server.log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class CsvStorage implements CheckStorage {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    // without it Excel reads the file in a local encoding
    private static final String BOM = "\uFEFF";
    private static final String HEADER =
            "started_at;finished_at;server;player;player_uuid;moderator;moderator_uuid;client_started;result;page";

    private static final int COLUMNS = HEADER.split(";").length;

    Path file;
    String server;

    @Override
    public void prepare() throws IOException {
        if (Files.notExists(file)) {
            append(BOM + HEADER);
        }
    }

    @Override
    public void write(CheckRecord check) throws IOException {
        prepare();
        append(String.join(
                ";",
                TIME.format(check.startedAt()),
                TIME.format(check.finishedAt()),
                text(server),
                text(check.player()),
                check.playerId().toString(),
                text(check.moderator()),
                check.moderatorId().toString(),
                String.valueOf(check.clientStarted()),
                check.result(),
                text(check.page())));
    }

    @Override
    public List<LoggedCheck> find(String nick, int limit) throws IOException {
        if (Files.notExists(file)) {
            return List.of();
        }
        Deque<LoggedCheck> found = new ArrayDeque<>();
        try (Stream<String> lines = Files.lines(file)) {
            lines.skip(1)
                    .map(CsvStorage::cells)
                    .filter(cells -> cells.size() == COLUMNS)
                    .forEach(cells -> {
                        if (!cells.get(3).equalsIgnoreCase(nick)
                                && !cells.get(5).equalsIgnoreCase(nick)) {
                            return;
                        }
                        found.add(check(cells));
                        if (found.size() > limit) {
                            found.remove();
                        }
                    });
        }
        return List.copyOf(found);
    }

    private static LoggedCheck check(List<String> cells) {
        CheckRecord check = new CheckRecord(
                LocalDateTime.parse(cells.get(0), TIME),
                LocalDateTime.parse(cells.get(1), TIME),
                cells.get(3),
                UUID.fromString(cells.get(4)),
                cells.get(5),
                UUID.fromString(cells.get(6)),
                Boolean.parseBoolean(cells.get(7)),
                cells.get(8),
                cells.get(9));
        return new LoggedCheck(cells.get(2), check);
    }

    private static List<String> cells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                // a doubled quote is a quote of the text
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append(c);
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ';' && !quoted) {
                cells.add(plain(cell.toString()));
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(plain(cell.toString()));
        return cells;
    }

    private static String plain(String cell) {
        return cell.matches("(?s)'[=+\\-@\t\r].*") ? cell.substring(1) : cell;
    }

    private void append(String line) throws IOException {
        Files.writeString(file, line + "\r\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static String text(String written) {
        // a record is one line
        String text = written.replaceAll("[\r\n]+", " ");
        // a spreadsheet would run a nick like "=1+1" as a formula
        String safe = text.matches("(?s)[=+\\-@\t].*") ? "'" + text : text;
        return safe.matches("(?s).*[;\"].*") ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }
}
