package com.ingsis.snippetManager.dto.event.format;

import java.util.UUID;

public record FormatResultEvent(UUID eventId, String userId, UUID snippetId, FormatStatus status) {}
