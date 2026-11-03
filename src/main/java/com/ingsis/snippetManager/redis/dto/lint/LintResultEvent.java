package com.ingsis.snippetManager.redis.dto.lint;

import java.util.List;
import java.util.UUID;

/** violations: one message per broken lint rule (empty when PASSED). */
public record LintResultEvent(String userId, UUID snippetId, LintStatus status, List<String> violations) {
}
