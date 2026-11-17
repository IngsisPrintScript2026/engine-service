package com.ingsis.snippetManager.inbox;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Survives the "restart" of the processor in the tests, like Redis in production. */
class InMemoryInboxStore implements InboxStore {

    private final Map<String, InboxEntry> entries = new LinkedHashMap<>();

    private static String key(InboxType type, String eventId) {
        return type + ":" + eventId;
    }

    @Override
    public boolean saveIfAbsent(InboxType type, String eventId, String payload) {
        return entries.putIfAbsent(
                        key(type, eventId), new InboxEntry(eventId, type, payload, 0, null))
                == null;
    }

    @Override
    public Optional<InboxEntry> find(InboxType type, String eventId) {
        return Optional.ofNullable(entries.get(key(type, eventId)));
    }

    @Override
    public int claim(InboxType type, String eventId) {
        InboxEntry entry = entries.get(key(type, eventId));
        int attempts = entry.attempts() + 1;
        entries.put(
                key(type, eventId),
                new InboxEntry(eventId, type, entry.payload(), attempts, entry.result()));
        return attempts;
    }

    @Override
    public void markProcessed(InboxType type, String eventId, String result) {
        InboxEntry entry = entries.get(key(type, eventId));
        entries.put(
                key(type, eventId),
                new InboxEntry(eventId, type, entry.payload(), entry.attempts(), result));
    }

    /** Every unprocessed request counts as stale: the tests do not wait. */
    @Override
    public List<String> unfinished(InboxType type, Duration olderThan) {
        List<String> ids = new ArrayList<>();
        for (InboxEntry entry : entries.values()) {
            if (entry.type() == type && !entry.processed()) {
                ids.add(entry.eventId());
            }
        }
        return ids;
    }
}
