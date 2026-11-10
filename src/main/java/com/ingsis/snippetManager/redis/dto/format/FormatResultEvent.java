package com.ingsis.snippetManager.redis.dto.format;

import java.util.UUID;

/** eventId: the request this result answers. */
public record FormatResultEvent(UUID eventId, String userId, UUID snippetId, FormatStatus status) {
}
