package ch.zako.cheathunter.core.backend.message;

import java.util.UUID;

public record AddMember(UUID id, String name, String role) {}
