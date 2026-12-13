package com.ingsis.snippetManager.interactive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.interactive.dto.InteractiveEventsResponse;
import com.ingsis.snippetManager.interactive.dto.StartInteractiveRequest;
import com.ingsis.snippetManager.intermediate.azureStorageConfig.AssetService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

class InteractiveExecutionServiceTest {

    private static final String GREETER =
            """
            const name: string = readInput("Name:");
            println("Hi " + name);
            const city: string = readInput("City:");
            println(name + " from " + city);
            """;

    private final InMemoryInteractiveSessionStore store = new InMemoryInteractiveSessionStore();
    private final AssetService assets = mock(AssetService.class);
    private final List<InteractiveExecutionService> instances = new ArrayList<>();

    @AfterEach
    void stopInstances() {
        instances.forEach(InteractiveExecutionService::shutdown);
    }

    @Test
    void streamsOutputsAndBlocksOnReadInputUntilTheUserAnswers() {
        InteractiveExecutionService engine = newInstance(10_000);
        String id = start(engine, GREETER);

        List<InteractiveEvent> seen =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.INPUT_REQUEST));
        assertEquals(List.of("Name:"), outputs(seen), "only the first prompt before answering");

        engine.sendInput("user-1", id, "Ana");
        waitFor(engine, id, events -> count(events, InteractiveEventType.INPUT_REQUEST) == 2);
        engine.sendInput("user-1", id, "Rosario");

        List<InteractiveEvent> all =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));
        assertEquals(List.of("Name:", "Hi Ana", "City:", "Ana from Rosario"), outputs(all));
        assertEquals(List.of(), last(all).errors());
        assertEquals(InteractiveStatus.FINISHED, store.find(id).orElseThrow().status());
    }

    @Test
    void aTestRunAnswersReadInputWithItsInputsWithoutWaitingForTheUser() {
        InteractiveExecutionService engine = newInstance(10_000);
        when(assets.getSnippet(any())).thenReturn(ResponseEntity.ok(GREETER));
        // US #9: only one input; the second readInput gets "" like POST /run/test
        String id =
                engine.start(
                        "user-1",
                        new StartInteractiveRequest(
                                UUID.randomUUID(),
                                SupportedLanguage.PRINTSCRIPT,
                                "1.1",
                                Map.of(),
                                List.of("Ana")));

        List<InteractiveEvent> all =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));

        assertEquals(List.of("Name:", "Hi Ana", "City:", "Ana from "), outputs(all));
        assertEquals(2, count(all, InteractiveEventType.INPUT_REQUEST));
        assertEquals(List.of(), last(all).errors());
        assertEquals(List.of("Ana"), store.find(id).orElseThrow().scriptedInputs());
    }

    @Test
    void engineCrashIsResumedByAnotherInstanceWithoutDuplicatingOutput() {
        InteractiveExecutionService first = newInstance(10_000);
        String id = start(first, GREETER);
        waitFor(first, id, events -> hasType(events, InteractiveEventType.INPUT_REQUEST));
        first.sendInput("user-1", id, "Ana");
        waitFor(first, id, events -> count(events, InteractiveEventType.INPUT_REQUEST) == 2);

        // The engine goes down while the snippet waits for the 2nd input; the user
        // answers meanwhile.
        first.shutdown();
        store.expireLease(id);
        store.addInput(id, "Rosario");

        InteractiveExecutionService second = newInstance(10_000);
        second.recoverOrphanSessions();

        List<InteractiveEvent> all =
                waitFor(second, id, events -> hasType(events, InteractiveEventType.FINISHED));
        assertEquals(List.of("Name:", "Hi Ana", "City:", "Ana from Rosario"), outputs(all));
        assertEquals(2, count(all, InteractiveEventType.INPUT_REQUEST));
        for (int i = 0; i < all.size(); i++) {
            assertEquals(
                    i, all.get(i).seq(), "seq must be contiguous: the client cursor stays valid");
        }
    }

    @Test
    void storageOutageStopsTheRunWithoutFinishingAndItIsResumedWhenBack() {
        InteractiveExecutionService engine = newInstance(10_000);
        String id = start(engine, GREETER);
        waitFor(engine, id, events -> hasType(events, InteractiveEventType.INPUT_REQUEST));

        store.down.set(true);
        engine.sendInput("user-1", id, "Ana");
        waitUntil(() -> store.runningSessionIds().contains(id) && !store.leaseHeld(id));
        assertEquals(InteractiveStatus.RUNNING, store.find(id).orElseThrow().status());

        store.down.set(false);
        engine.recoverOrphanSessions();
        waitFor(engine, id, events -> count(events, InteractiveEventType.INPUT_REQUEST) == 2);
        engine.sendInput("user-1", id, "Rosario");

        List<InteractiveEvent> all =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));
        assertEquals(List.of("Name:", "Hi Ana", "City:", "Ana from Rosario"), outputs(all));
    }

    @Test
    void readsFromTheClientCursor() {
        InteractiveExecutionService engine = newInstance(10_000);
        String id = start(engine, "println(\"a\");\nprintln(\"b\");\nprintln(\"c\");");
        waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));

        InteractiveEventsResponse fromSecond = engine.events("user-1", id, 1, Duration.ZERO);

        assertEquals(List.of("b", "c"), outputs(fromSecond.events()));
        assertEquals(4, fromSecond.next());
        assertTrue(fromSecond.finished());
    }

    @Test
    void retriedInputWithSameIndexIsNotDuplicated() {
        InteractiveExecutionService engine = newInstance(10_000);
        String id = start(engine, GREETER);
        waitFor(engine, id, events -> hasType(events, InteractiveEventType.INPUT_REQUEST));

        engine.sendInput("user-1", id, "Ana", 0L);
        engine.sendInput("user-1", id, "Ana", 0L); // retry after a lost response
        assertThrows(
                ResponseStatusException.class, () -> engine.sendInput("user-1", id, "skip", 5L));
        engine.sendInput("user-1", id, "Rosario", 1L);

        List<InteractiveEvent> all =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));
        assertEquals(List.of("Name:", "Hi Ana", "City:", "Ana from Rosario"), outputs(all));
    }

    @Test
    void sessionsOfOtherUsersAreNotVisible() {
        InteractiveExecutionService engine = newInstance(10_000);
        String id = start(engine, "println(1);");

        assertThrows(
                ResponseStatusException.class,
                () -> engine.events("intruder", id, 0, Duration.ZERO));
        assertThrows(ResponseStatusException.class, () -> engine.sendInput("intruder", id, "x"));
    }

    @Test
    void outputLimitFinishesTheSessionWithAnError() {
        InteractiveExecutionService engine = newInstance(2);
        String id = start(engine, "println(1);\nprintln(2);\nprintln(3);");

        List<InteractiveEvent> all =
                waitFor(engine, id, events -> hasType(events, InteractiveEventType.FINISHED));

        assertEquals(List.of("1", "2"), outputs(all));
        assertTrue(
                last(all).errors().get(0).contains("Output limit"),
                () -> last(all).errors().toString());
    }

    private InteractiveExecutionService newInstance(int maxEvents) {
        InteractiveExecutionService instance =
                new InteractiveExecutionService(
                        store,
                        assets,
                        new LanguageEngineFactory(),
                        new InteractiveSettings(
                                4,
                                Duration.ofSeconds(15),
                                Duration.ofSeconds(10),
                                Duration.ofMillis(10),
                                maxEvents));
        instances.add(instance);
        return instance;
    }

    private String start(InteractiveExecutionService engine, String code) {
        UUID snippetId = UUID.randomUUID();
        when(assets.getSnippet(any())).thenReturn(ResponseEntity.ok(code));
        return engine.start(
                "user-1",
                new StartInteractiveRequest(
                        snippetId, SupportedLanguage.PRINTSCRIPT, "1.1", Map.of()));
    }

    private List<InteractiveEvent> waitFor(
            InteractiveExecutionService engine,
            String id,
            Predicate<List<InteractiveEvent>> condition) {
        Instant deadline = Instant.now().plusSeconds(10);
        while (Instant.now().isBefore(deadline)) {
            List<InteractiveEvent> events =
                    engine.events("user-1", id, 0, Duration.ofMillis(50)).events();
            if (condition.test(events)) {
                return events;
            }
        }
        throw new AssertionError("Timed out; events: " + store.eventsFrom(id, 0));
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) {
        Instant deadline = Instant.now().plusSeconds(10);
        while (!condition.getAsBoolean()) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("Timed out");
            }
            Thread.onSpinWait();
        }
    }

    private static boolean hasType(List<InteractiveEvent> events, InteractiveEventType type) {
        return events.stream().anyMatch(e -> e.type() == type);
    }

    private static long count(List<InteractiveEvent> events, InteractiveEventType type) {
        return events.stream().filter(e -> e.type() == type).count();
    }

    private static List<String> outputs(List<InteractiveEvent> events) {
        return events.stream()
                .filter(e -> e.type() == InteractiveEventType.OUTPUT)
                .map(InteractiveEvent::text)
                .toList();
    }

    private static InteractiveEvent last(List<InteractiveEvent> events) {
        return events.get(events.size() - 1);
    }
}
