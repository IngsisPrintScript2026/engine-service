package com.ingsis.snippetManager.dto.event.test;

import java.util.UUID;

public record TestResultEvent(
        String userId, UUID testId, UUID snippetId, SnippetTestStatus status) {}
