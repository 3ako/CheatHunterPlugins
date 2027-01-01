package ch.zako.cheathunter.server.log;

import ch.zako.cheathunter.server.config.CheckLogSettings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class MysqlStorage implements CheckStorage {
    private static final String DRIVER = "com.mysql.cj.jdbc.Driver";
    private static final String TIMEOUT_MILLIS = "5000";
    private static final String CREATE = """
            CREATE TABLE IF NOT EXISTS cheathunter_checks (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                started_at DATETIME NOT NULL,
                finished_at DATETIME NOT NULL,
                server VARCHAR(255) NOT NULL,
                player VARCHAR(255) NOT NULL,
                player_uuid CHAR(36) NOT NULL,
                moderator VARCHAR(255) NOT NULL,
                moderator_uuid CHAR(36) NOT NULL,
                client_started BOOLEAN NOT NULL,
                result VARCHAR(32) NOT NULL,
                page VARCHAR(255) NOT NULL
            ) DEFAULT CHARSET = utf8mb4""";
    private static final String INSERT = """
            INSERT INTO cheathunter_checks (started_at, finished_at, server, player, player_uuid,
                moderator, moderator_uuid, client_started, result, page)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";

    private static final String FIND = """
            SELECT server, started_at, finished_at, player, player_uuid, moderator, moderator_uuid, client_started,
                result, page
            FROM cheathunter_checks WHERE player = ? OR moderator = ? ORDER BY id DESC LIMIT ?""";

    CheckLogSettings.Mysql settings;
    String server;

    @NonFinal
    boolean prepared;

    @Override
    public void prepare() throws SQLException {
        try (Connection connection = connect()) {
            create(connection);
        }
    }

    @Override
    public void write(CheckRecord check) throws SQLException {
        try (Connection connection = connect()) {
            create(connection);
            try (PreparedStatement insert = connection.prepareStatement(INSERT)) {
                insert.setObject(1, check.startedAt());
                insert.setObject(2, check.finishedAt());
                insert.setString(3, server);
                insert.setString(4, check.player());
                insert.setString(5, check.playerId().toString());
                insert.setString(6, check.moderator());
                insert.setString(7, check.moderatorId().toString());
                insert.setBoolean(8, check.clientStarted());
                insert.setString(9, check.result());
                insert.setString(10, check.page());
                insert.executeUpdate();
            }
        }
    }

    @Override
    public List<LoggedCheck> find(String nick, int limit) throws SQLException {
        try (Connection connection = connect()) {
            create(connection);
            try (PreparedStatement find = connection.prepareStatement(FIND)) {
                find.setString(1, nick);
                find.setString(2, nick);
                find.setInt(3, limit);
                return read(find);
            }
        }
    }

    private static List<LoggedCheck> read(PreparedStatement find) throws SQLException {
        List<LoggedCheck> found = new ArrayList<>();
        try (ResultSet rows = find.executeQuery()) {
            while (rows.next()) {
                CheckRecord check = new CheckRecord(
                        rows.getObject("started_at", LocalDateTime.class),
                        rows.getObject("finished_at", LocalDateTime.class),
                        rows.getString("player"),
                        UUID.fromString(rows.getString("player_uuid")),
                        rows.getString("moderator"),
                        UUID.fromString(rows.getString("moderator_uuid")),
                        rows.getBoolean("client_started"),
                        rows.getString("result"),
                        rows.getString("page"));
                found.add(new LoggedCheck(rows.getString("server"), check));
            }
        }
        Collections.reverse(found);
        return found;
    }

    private void create(Connection connection) throws SQLException {
        if (prepared) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(CREATE);
        }
        prepared = true;
    }

    // checks are rare: a connection per record never goes stale
    private Connection connect() throws SQLException {
        try {
            // comes with the server, but DriverManager does not see it by itself
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("This server has no MySQL driver", e);
        }
        Properties properties = new Properties();
        properties.setProperty("user", settings.username());
        properties.setProperty("password", settings.password());
        properties.setProperty("connectTimeout", TIMEOUT_MILLIS);
        properties.setProperty("socketTimeout", TIMEOUT_MILLIS);
        return DriverManager.getConnection(
                "jdbc:mysql://" + settings.host() + ":" + settings.port() + "/" + settings.database(), properties);
    }
}
