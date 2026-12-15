package com.ingsis.snippetManager.dto.event.lint;

import java.util.List;
import java.util.UUID;

public record LintResultEvent(
        UUID eventId, String userId, UUID snippetId, LintStatus status, List<String> violations) {}
