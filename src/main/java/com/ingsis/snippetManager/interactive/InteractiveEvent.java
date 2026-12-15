package com.ingsis.snippetManager.interactive;

import java.util.List;

public record InteractiveEvent(
        long seq, InteractiveEventType type, String text, List<String> errors) {}
