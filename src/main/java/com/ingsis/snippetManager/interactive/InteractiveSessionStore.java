package com.ingsis.snippetManager.interactive;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Durable state of the interactive executions. Events and inputs are
 * append-only queues: a client that loses connection reads again from its
 * cursor, and an engine that goes down replays the execution with the inputs
 * already received.
 */
public interface InteractiveSessionStore {

    void create(InteractiveSession session);

    Optional<InteractiveSession> find(String sessionId);

    void markFinished(String sessionId);

    /** Appends an event and returns its seq. */
    long appendEvent(String sessionId, InteractiveEventType type, String text, List<String> errors);

    long eventCount(String sessionId);

    /** Events with seq >= from, in order. */
    List<InteractiveEvent> eventsFrom(String sessionId, long from);

    void addInput(String sessionId, String value);

    long inputCount(String sessionId);

    /** The index-th input the user sent (0-based), if it already arrived. */
    Optional<String> input(String sessionId, int index);

    /**
     * Takes ownership of the execution if nobody holds it (or the holder stopped
     * renewing it).
     */
    boolean tryAcquireLease(String sessionId, String holder, Duration ttl);

    /** Returns false if the lease was lost (another instance took the session). */
    boolean renewLease(String sessionId, String holder, Duration ttl);

    void releaseLease(String sessionId, String holder);

    Set<String> runningSessionIds();

    /** Drops a session id whose data already expired. */
    void forget(String sessionId);
}
