package com.ingsis.snippetManager.dto.event.format;

import java.util.UUID;

/** eventId: the request this result answers. */
public record FormatResultEvent(UUID eventId, String userId, UUID snippetId, FormatStatus status) {}
