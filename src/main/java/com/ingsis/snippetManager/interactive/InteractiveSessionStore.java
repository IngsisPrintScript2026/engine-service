package com.ingsis.snippetManager.interactive;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface InteractiveSessionStore {

    void create(InteractiveSession session);

    Optional<InteractiveSession> find(String sessionId);

    void markFinished(String sessionId);

    long appendEvent(String sessionId, InteractiveEventType type, String text, List<String> errors);

    long eventCount(String sessionId);

    List<InteractiveEvent> eventsFrom(String sessionId, long from);

    void addInput(String sessionId, String value);

    long inputCount(String sessionId);

    Optional<String> input(String sessionId, int index);

    boolean tryAcquireLease(String sessionId, String holder, Duration ttl);

    boolean renewLease(String sessionId, String holder, Duration ttl);

    void releaseLease(String sessionId, String holder);

    Set<String> runningSessionIds();

    void forget(String sessionId);
}
