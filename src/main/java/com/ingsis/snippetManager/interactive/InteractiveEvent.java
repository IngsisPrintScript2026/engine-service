package com.ingsis.snippetManager.interactive;

import java.util.List;

/** seq is the event's position in the session (0, 1, 2...): the client's read cursor. */
public record InteractiveEvent(
        long seq, InteractiveEventType type, String text, List<String> errors) {}
