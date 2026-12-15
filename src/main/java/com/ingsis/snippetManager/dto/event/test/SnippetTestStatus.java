package com.ingsis.snippetManager.dto.event.test;

/**
 * Result the engine reports; PENDING lives only in the snippet service, while a request is on its
 * way.
 */
public enum SnippetTestStatus {
    PASSED,
    FAILED
}
