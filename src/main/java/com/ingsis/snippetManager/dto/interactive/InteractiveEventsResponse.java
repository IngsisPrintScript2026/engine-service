package com.ingsis.snippetManager.dto.interactive;

import com.ingsis.snippetManager.interactive.InteractiveEvent;
import java.util.List;

public record InteractiveEventsResponse(
        List<InteractiveEvent> events, long next, boolean finished) {}
