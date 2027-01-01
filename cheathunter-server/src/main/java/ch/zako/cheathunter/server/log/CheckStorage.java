package ch.zako.cheathunter.server.log;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

interface CheckStorage {
    void prepare() throws IOException, SQLException;

    void write(CheckRecord check) throws IOException, SQLException;

    // the last checks of this player or by this moderator, the newest at the end
    List<LoggedCheck> find(String nick, int limit) throws IOException, SQLException;
}
