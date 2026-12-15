package com.ingsis.snippetManager.dto.interactive;

import com.ingsis.snippetManager.interactive.InteractiveEvent;
import java.util.List;

/** next: cursor for the following request (seq of the next event). */
public record InteractiveEventsResponse(
        List<InteractiveEvent> events, long next, boolean finished) {}
