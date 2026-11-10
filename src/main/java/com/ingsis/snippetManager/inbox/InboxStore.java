package com.ingsis.snippetManager.inbox;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Durable storage of the received requests. */
public interface InboxStore {

    /**
     * Stores the request. Returns false if that event was already received.
     */
    boolean saveIfAbsent(InboxType type, String eventId, String payload);

    Optional<InboxEntry> find(InboxType type, String eventId);

    /**
     * Registers a processing attempt and returns how many there have been.
     */
    int claim(InboxType type, String eventId);

    /** Stores the answer and stops tracking the request as unfinished. */
    void markProcessed(InboxType type, String eventId, String result);

    /**
     * Requests received but not processed whose last attempt is older than
     * {@code olderThan}: the process that had them died or failed.
     */
    List<String> unfinished(InboxType type, Duration olderThan);
}
