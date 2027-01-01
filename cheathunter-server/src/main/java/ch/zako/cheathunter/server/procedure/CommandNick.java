package ch.zako.cheathunter.server.procedure;

import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;

@UtilityClass
class CommandNick {
    // an offline-mode server lets in "@a" and "*": the console would punish everybody
    private final Pattern SAFE = Pattern.compile("[.*]?[\\p{L}\\p{N}_][\\p{L}\\p{N}_-]*");

    boolean safe(String nick) {
        return SAFE.matcher(nick).matches();
    }
}
