package com.ingsis.snippetManager.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ingsis.snippetManager.support.FakeRedis;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US #12 and #15: a request is stored once, counted per attempt and closed when processed. */
class RedisInboxStoreTest {

    private final FakeRedis redis = new FakeRedis();
    private final RedisInboxStore store = new RedisInboxStore(redis.template, 24);

    @Test
    void savesARequestOnlyOnce() {
        assertTrue(store.saveIfAbsent(InboxType.LINT, "e1", "{}"));
        assertFalse(store.saveIfAbsent(InboxType.LINT, "e1", "{otro}"));

        InboxEntry entry = store.find(InboxType.LINT, "e1").orElseThrow();
        assertEquals("{}", entry.payload());
        assertEquals(0, entry.attempts());
        assertTrue(store.find(InboxType.FORMAT, "e1").isEmpty());
    }

    @Test
    void countsAttemptsAndListsUnfinishedUntilProcessed() {
        store.saveIfAbsent(InboxType.FORMAT, "e1", "{}");
        assertEquals(1, store.claim(InboxType.FORMAT, "e1"));
        assertEquals(2, store.claim(InboxType.FORMAT, "e1"));
        assertEquals(List.of("e1"), store.unfinished(InboxType.FORMAT, Duration.ZERO));

        store.markProcessed(InboxType.FORMAT, "e1", "done");

        assertEquals("done", store.find(InboxType.FORMAT, "e1").orElseThrow().result());
        assertTrue(store.unfinished(InboxType.FORMAT, Duration.ZERO).isEmpty());
    }
}
