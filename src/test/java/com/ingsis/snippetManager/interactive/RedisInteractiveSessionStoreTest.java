package com.ingsis.snippetManager.interactive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.support.FakeRedis;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US #10: sessions, their events, inputs and leases survive in Redis. */
class RedisInteractiveSessionStoreTest {

    private final FakeRedis redis = new FakeRedis();
    private final RedisInteractiveSessionStore store =
            new RedisInteractiveSessionStore(
                    redis.template, new ObjectMapper(), Duration.ofHours(1));
    private final InteractiveSession session =
            new InteractiveSession(
                    "s1",
                    "ana",
                    UUID.randomUUID(),
                    SupportedLanguage.PRINTSCRIPT,
                    "1.1",
                    Map.of("NOMBRE", "Ana"),
                    InteractiveStatus.RUNNING);

    @Test
    void createsFindsAndFinishesASession() {
        store.create(session);

        assertEquals(Optional.of(session), store.find("s1"));
        assertEquals(Set.of("s1"), store.runningSessionIds());

        store.markFinished("s1");
        assertEquals(InteractiveStatus.FINISHED, store.find("s1").orElseThrow().status());
        assertTrue(store.runningSessionIds().isEmpty());
        assertTrue(store.find("otra").isEmpty());
    }

    @Test
    void keepsTheInputsOfATestRun() {
        InteractiveSession testRun =
                new InteractiveSession(
                        "t1",
                        "ana",
                        UUID.randomUUID(),
                        SupportedLanguage.PRINTSCRIPT,
                        "1.1",
                        Map.of(),
                        InteractiveStatus.RUNNING,
                        java.util.List.of("1", "2"));
        store.create(testRun);
        store.create(session);

        assertEquals(java.util.List.of("1", "2"), store.find("t1").orElseThrow().scriptedInputs());
        assertTrue(store.find("t1").orElseThrow().scripted());
        assertFalse(store.find("s1").orElseThrow().scripted());
    }

    @Test
    void keepsEventsInOrder() {
        store.create(session);
        assertEquals(0, store.appendEvent("s1", InteractiveEventType.OUTPUT, "hola", null));
        assertEquals(1, store.appendEvent("s1", InteractiveEventType.FINISHED, null, List.of("x")));

        assertEquals(2, store.eventCount("s1"));
        List<InteractiveEvent> fromOne = store.eventsFrom("s1", 1);
        assertEquals(1, fromOne.size());
        assertEquals(List.of("x"), fromOne.get(0).errors());
        assertEquals("hola", store.eventsFrom("s1", -5).get(0).text());
    }

    @Test
    void storesInputsByIndex() {
        store.addInput("s1", "Ana");
        store.addInput("s1", null);

        assertEquals(2, store.inputCount("s1"));
        assertEquals(Optional.of("Ana"), store.input("s1", 0));
        assertEquals(Optional.of(""), store.input("s1", 1));
        assertTrue(store.input("s1", 2).isEmpty());
    }

    @Test
    void onlyTheHolderRenewsOrReleasesTheLease() {
        Duration ttl = Duration.ofSeconds(15);
        assertTrue(store.tryAcquireLease("s1", "a", ttl));
        assertFalse(store.tryAcquireLease("s1", "b", ttl));
        assertTrue(store.renewLease("s1", "a", ttl));
        assertFalse(store.renewLease("s1", "b", ttl));

        store.releaseLease("s1", "b");
        assertFalse(store.tryAcquireLease("s1", "b", ttl));
        store.releaseLease("s1", "a");
        assertTrue(store.tryAcquireLease("s1", "b", ttl));
    }

    @Test
    void forgetsARunningSession() {
        store.create(session);
        store.forget("s1");
        assertTrue(store.runningSessionIds().isEmpty());
    }
}
