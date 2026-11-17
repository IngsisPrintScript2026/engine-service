package com.ingsis.snippetManager.inbox;

/**
 * A request as it was received. {@code result} is the published answer once it was processed (null
 * until then).
 */
public record InboxEntry(
        String eventId, InboxType type, String payload, int attempts, String result) {

    public boolean processed() {
        return result != null;
    }
}
