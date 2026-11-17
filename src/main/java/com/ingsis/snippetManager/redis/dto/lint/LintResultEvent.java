package com.ingsis.snippetManager.redis.dto.lint;

import java.util.List;
import java.util.UUID;

/**
 * eventId: the request this result answers. violations: one message per broken lint rule (empty
 * when PASSED).
 */
public record LintResultEvent(
        UUID eventId, String userId, UUID snippetId, LintStatus status, List<String> violations) {}
