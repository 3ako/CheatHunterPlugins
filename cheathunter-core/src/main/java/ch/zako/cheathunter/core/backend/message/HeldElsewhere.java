package ch.zako.cheathunter.core.backend.message;

import java.util.Set;
import java.util.UUID;

// checks that another server holds
public record HeldElsewhere(Set<UUID> checks) {}
