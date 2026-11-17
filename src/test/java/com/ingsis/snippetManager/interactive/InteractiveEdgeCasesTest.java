package com.ingsis.snippetManager.interactive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.intermediate.azureStorageConfig.AssetService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** US #10: the failure paths of the interactive execution, with a store that can misbehave. */
class InteractiveEdgeCasesTest {

    private static final String ASKS = "const n: string = readInput(\"N?\");\nprintln(n);\n";

    private final InteractiveSessionStore store = mock(InteractiveSessionStore.class);
    private final AssetService assets = mock(AssetService.class);
    private final InteractiveExecutionService service =
            new InteractiveExecutionService(
                    store,
                    assets,
                    new LanguageEngineFactory(),
                    new InteractiveSettings(
                            2,
                            Duration.ofSeconds(15),
                            Duration.ofMillis(200),
                            Duration.ofMillis(10),
                            100));

    @AfterEach
    void stop() {
        service.shutdown();
    }

    private InteractiveSession session(InteractiveStatus status) {
        return new InteractiveSession(
                "s1",
                "ana",
                UUID.randomUUID(),
                SupportedLanguage.PRINTSCRIPT,
                "1.1",
                Map.of(),
                status);
    }

    @Test
    void rejectsAnIncompleteStartAndUnknownSessions() {
        ResponseStatusException bad =
                assertThrows(ResponseStatusException.class, () -> service.start("ana", null));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        when(store.find("s1")).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> service.sendInput("ana", "s1", "x"));
    }

    @Test
    void noInputAfterTheSessionFinished() {
        when(store.find("s1")).thenReturn(Optional.of(session(InteractiveStatus.FINISHED)));
        ResponseStatusException done =
                assertThrows(
                        ResponseStatusException.class, () -> service.sendInput("ana", "s1", "x"));
        assertEquals(HttpStatus.CONFLICT, done.getStatusCode());
    }

    @Test
    void eventsOfAFinishedSessionReturnAtOnce() {
        when(store.find("s1")).thenReturn(Optional.of(session(InteractiveStatus.FINISHED)));
        when(store.eventsFrom("s1", 0)).thenReturn(List.of());
        assertTrue(service.events("ana", "s1", 0, Duration.ofSeconds(5)).finished());
    }

    @Test
    void recoveryForgetsGoneSessionsAndSurvivesARedisFailure() {
        when(store.runningSessionIds()).thenReturn(Set.of("gone"));
        when(store.find("gone")).thenReturn(Optional.empty());
        service.recoverOrphanSessions();
        verify(store).forget("gone");

        when(store.runningSessionIds()).thenThrow(new IllegalStateException("Redis down"));
        service.recoverOrphanSessions();
    }

    @Test
    void aMissingSnippetFinishesWithAnError() {
        when(store.runningSessionIds()).thenReturn(Set.of("s1"));
        when(store.find("s1")).thenReturn(Optional.of(session(InteractiveStatus.RUNNING)));
        when(store.tryAcquireLease(eq("s1"), anyString(), any())).thenReturn(true);
        when(assets.getSnippet(any())).thenReturn(ResponseEntity.notFound().build());

        service.recoverOrphanSessions();

        verify(store, timeout(2000))
                .appendEvent(
                        "s1", InteractiveEventType.FINISHED, null, List.of("Snippet not found"));
        verify(store, timeout(2000)).markFinished("s1");
    }

    @Test
    void aSilentUserTimesOutTheInput() {
        when(store.runningSessionIds()).thenReturn(Set.of("s1"));
        when(store.find("s1")).thenReturn(Optional.of(session(InteractiveStatus.RUNNING)));
        when(store.tryAcquireLease(eq("s1"), anyString(), any())).thenReturn(true);
        when(store.input(eq("s1"), anyInt())).thenReturn(Optional.empty());
        when(assets.getSnippet(any())).thenReturn(ResponseEntity.ok(ASKS));

        service.recoverOrphanSessions();

        verify(store, timeout(3000)).markFinished("s1");
    }

    @Test
    void aLostOrUnrenewableLeaseStopsTheRunHere() {
        when(store.runningSessionIds()).thenReturn(Set.of("s1"));
        when(store.find("s1")).thenReturn(Optional.of(session(InteractiveStatus.RUNNING)));
        when(store.tryAcquireLease(eq("s1"), anyString(), any())).thenReturn(true);
        when(store.input(eq("s1"), anyInt())).thenThrow(new IllegalStateException("Redis down"));
        when(assets.getSnippet(any())).thenReturn(ResponseEntity.ok(ASKS));
        when(store.renewLease(eq("s1"), anyString(), any()))
                .thenThrow(new IllegalStateException("Redis down"))
                .thenReturn(false);
        doThrow(new IllegalStateException("Redis down"))
                .when(store)
                .releaseLease(eq("s1"), anyString());

        service.recoverOrphanSessions();
        service.renewLeases();
        service.renewLeases();
        service.shutdown();
        service.recoverOrphanSessions();
    }
}
