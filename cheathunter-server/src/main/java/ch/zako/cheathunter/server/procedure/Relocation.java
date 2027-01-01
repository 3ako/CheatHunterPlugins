package ch.zako.cheathunter.server.procedure;

import java.util.Set;
import lombok.experimental.UtilityClass;

@UtilityClass
public class Relocation {
    // the server moves the player itself; by name: 1.16.5 does not have them all
    private final Set<String> INTERNAL = Set.of("UNKNOWN", "DISMOUNT", "EXIT_BED");

    public boolean leaves(String cause, boolean sameWorld, double distance) {
        return !sameWorld || !INTERNAL.contains(cause) && distance >= 1;
    }
}
