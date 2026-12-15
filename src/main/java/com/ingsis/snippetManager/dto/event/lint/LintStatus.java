package com.ingsis.snippetManager.dto.event.lint;

/**
 * Result the engine reports; PENDING lives only in the snippet service, while a request is on its
 * way.
 */
public enum LintStatus {
    PASSED,
    FAILED
}
