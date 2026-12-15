package com.ingsis.snippetManager.dto.event.format;

/**
 * Result the engine reports; PENDING lives only in the snippet service, while a request is on its
 * way.
 */
public enum FormatStatus {
    PASSED,
    FAILED
}
