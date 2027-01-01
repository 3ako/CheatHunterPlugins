package ch.zako.cheathunter.core.event;

import ch.zako.cheathunter.api.PlatformPlayer;
import java.util.UUID;

public record BasicPlayer(UUID id, String nick) implements PlatformPlayer {}
