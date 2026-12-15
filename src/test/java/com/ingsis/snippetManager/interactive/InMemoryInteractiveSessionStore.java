package com.ingsis.snippetManager.interactive;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shared by several service instances in the tests, like Redis in production. */
class InMemoryInteractiveSessionStore implements InteractiveSessionStore {

    private final Map<String, InteractiveSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, List<InteractiveEvent>> events = new ConcurrentHashMap<>();
    private final Map<String, List<String>> inputs = new ConcurrentHashMap<>();
    private final Map<String, String> leases = new ConcurrentHashMap<>();

    /** While true, every write fails (simulates Redis being down). */
    final AtomicBoolean down = new AtomicBoolean(false);

    @Override
    public void create(InteractiveSession session) {
        sessions.put(session.id(), session);
        events.put(session.id(), new CopyOnWriteArrayList<>());
        inputs.put(session.id(), new CopyOnWriteArrayList<>());
    }

    @Override
    public Optional<InteractiveSession> find(String sessionId) {
        return Optional.ofNullable(sessions.get(sessionId));
    }

    @Override
    public void markFinished(String sessionId) {
        sessions.computeIfPresent(
                sessionId,
                (id, s) ->
                        new InteractiveSession(
                                s.id(),
                                s.owner(),
                                s.snippetId(),
                                s.language(),
                                s.version(),
                                s.envs(),
                                InteractiveStatus.FINISHED,
                                s.scriptedInputs()));
    }

    @Override
    public synchronized long appendEvent(
            String sessionId, InteractiveEventType type, String text, List<String> errors) {
        if (down.get()) {
            throw new IllegalStateException("Redis is down");
        }
        List<InteractiveEvent> list = events.get(sessionId);
        long seq = list.size();
        list.add(new InteractiveEvent(seq, type, text, errors));
        return seq;
    }

    @Override
    public long eventCount(String sessionId) {
        return events.get(sessionId).size();
    }

    @Override
    public List<InteractiveEvent> eventsFrom(String sessionId, long from) {
        List<InteractiveEvent> snapshot = List.copyOf(events.get(sessionId)); // atomic, like LRANGE
        return from >= snapshot.size()
                ? List.of()
                : new ArrayList<>(snapshot.subList((int) from, snapshot.size()));
    }

    @Override
    public void addInput(String sessionId, String value) {
        inputs.get(sessionId).add(value);
    }

    @Override
    public long inputCount(String sessionId) {
        return inputs.get(sessionId).size();
    }

    @Override
    public Optional<String> input(String sessionId, int index) {
        List<String> list = inputs.get(sessionId);
        return index < list.size() ? Optional.of(list.get(index)) : Optional.empty();
    }

    @Override
    public boolean tryAcquireLease(String sessionId, String holder, Duration ttl) {
        return leases.putIfAbsent(sessionId, holder) == null;
    }

    @Override
    public boolean renewLease(String sessionId, String holder, Duration ttl) {
        return holder.equals(leases.get(sessionId));
    }

    @Override
    public void releaseLease(String sessionId, String holder) {
        leases.remove(sessionId, holder);
    }

    boolean leaseHeld(String sessionId) {
        return leases.containsKey(sessionId);
    }

    /** Simulates the TTL of a crashed instance's lease running out. */
    void expireLease(String sessionId) {
        leases.remove(sessionId);
    }

    @Override
    public Set<String> runningSessionIds() {
        return sessions.values().stream()
                .filter(s -> s.status() == InteractiveStatus.RUNNING)
                .map(InteractiveSession::id)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Override
    public void forget(String sessionId) {
        sessions.remove(sessionId);
    }
}
