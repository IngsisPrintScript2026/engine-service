package com.ingsis.snippetManager.interactive;

import com.ingsis.snippetManager.engine.ExecutionIO;
import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import com.ingsis.snippetManager.interactive.dto.InteractiveEventsResponse;
import com.ingsis.snippetManager.interactive.dto.StartInteractiveRequest;
import com.ingsis.snippetManager.intermediate.azureStorageConfig.AssetService;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * US #10: interactive execution. Each session runs on its own thread: what the snippet prints is
 * appended to the session's event queue as soon as it is evaluated, and each readInput publishes an
 * INPUT_REQUEST and blocks the thread until the user's input arrives.
 *
 * <p>Fault tolerance:
 *
 * <ul>
 *   <li>Client goes down: events stay queued; it reconnects and reads from its cursor.
 *   <li>Engine goes down: the instance that runs the session renews a lease; when it stops renewing
 *       it, {@link #recoverOrphanSessions()} (on this or another instance, once it is back up)
 *       takes the session and re-runs it with the inputs already received. PrintScript is
 *       deterministic for the same inputs and envs, so already queued events are skipped and it
 *       continues where it was left.
 *   <li>Redis goes down: the execution stops without marking the session finished, and is resumed
 *       the same way when Redis comes back.
 * </ul>
 */
@Service
public class InteractiveExecutionService {

    private static final Logger logger = LoggerFactory.getLogger(InteractiveExecutionService.class);
    private static final String RECOVERY_INITIAL_DELAY =
            "${interactive.recovery-initial-delay-ms:5000}";
    private static final String RECOVERY_DELAY = "${interactive.recovery-ms:10000}";

    private final InteractiveSessionStore store;
    private final AssetService assetService;
    private final LanguageEngineFactory engines;
    private final ExecutorService executor;
    private final String instanceId = UUID.randomUUID().toString();
    private final Map<String, SessionSink> runningHere = new ConcurrentHashMap<>();
    private final Duration leaseTtl;
    private final Duration inputTimeout;
    private final Duration pollInterval;
    private final int maxEvents;
    private volatile boolean shuttingDown;

    public InteractiveExecutionService(
            InteractiveSessionStore store,
            AssetService assetService,
            LanguageEngineFactory engines,
            InteractiveSettings settings) {
        this.store = store;
        this.assetService = assetService;
        this.engines = engines;
        this.executor =
                Executors.newFixedThreadPool(
                        settings.maxSessions(),
                        runnable -> {
                            Thread thread = new Thread(runnable, "interactive-session");
                            thread.setDaemon(true);
                            return thread;
                        });
        this.leaseTtl = settings.leaseTtl();
        this.inputTimeout = settings.inputTimeout();
        this.pollInterval = settings.pollInterval();
        this.maxEvents = settings.maxEvents();
    }

    public String start(String owner, StartInteractiveRequest request) {
        if (request == null || request.snippetId() == null || request.language() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "snippetId and language are required");
        }
        String sessionId = UUID.randomUUID().toString();
        store.create(newSession(sessionId, owner, request));
        if (store.tryAcquireLease(sessionId, instanceId, leaseTtl)) {
            launch(sessionId);
        }
        return sessionId;
    }

    private static InteractiveSession newSession(
            String sessionId, String owner, StartInteractiveRequest request) {
        return new InteractiveSession(
                sessionId,
                owner,
                request.snippetId(),
                request.language(),
                request.version(),
                request.envs() == null ? Map.of() : request.envs(),
                InteractiveStatus.RUNNING,
                request.inputs() == null ? null : List.copyOf(request.inputs()));
    }

    public void sendInput(String owner, String sessionId, String value) {
        sendInput(owner, sessionId, value, null);
    }

    /**
     * index: position of this input (0-based) as counted by the client. The client retries queued
     * inputs after a connection loss, so an index already received is ignored instead of
     * duplicating the input. Without index it is appended.
     */
    public synchronized void sendInput(String owner, String sessionId, String value, Long index) {
        InteractiveSession session = ownedSession(owner, sessionId);
        if (index != null) {
            long received = store.inputCount(sessionId);
            if (index < received) {
                return;
            }
            if (index > received) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Expected input #" + received + " but got #" + index);
            }
        }
        if (session.status() == InteractiveStatus.FINISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Execution already finished");
        }
        store.addInput(sessionId, value);
    }

    /**
     * Long polling: returns as soon as there are events with seq >= from, or after {@code wait}
     * with an empty list.
     */
    public InteractiveEventsResponse events(
            String owner, String sessionId, long from, Duration wait) {
        ownedSession(owner, sessionId);
        Instant deadline = Instant.now().plus(wait);
        while (true) {
            List<InteractiveEvent> events = store.eventsFrom(sessionId, from);
            boolean finished = isFinished(sessionId, events);
            if (!events.isEmpty() || finished || !Instant.now().isBefore(deadline)) {
                return new InteractiveEventsResponse(events, from + events.size(), finished);
            }
            sleep(pollInterval);
        }
    }

    /** Keeps the lease of the sessions this instance is running; a lost lease stops the run. */
    @Scheduled(fixedDelayString = "${interactive.heartbeat-ms:5000}")
    public void renewLeases() {
        runningHere.forEach(
                (sessionId, sink) -> {
                    try {
                        if (!store.renewLease(sessionId, instanceId, leaseTtl)) {
                            logger.warn(
                                    "[INTERACTIVE] Lost lease of session {}, stopping it here",
                                    sessionId);
                            sink.abort();
                        }
                    } catch (RuntimeException e) {
                        logger.warn(
                                "[INTERACTIVE] Could not renew lease of {}: {}",
                                sessionId,
                                e.getMessage());
                    }
                });
    }

    /** Takes the unfinished sessions nobody is running (e.g. after an engine crash). */
    @Scheduled(initialDelayString = RECOVERY_INITIAL_DELAY, fixedDelayString = RECOVERY_DELAY)
    public void recoverOrphanSessions() {
        if (shuttingDown) {
            return;
        }
        try {
            for (String sessionId : store.runningSessionIds()) {
                if (runningHere.containsKey(sessionId)) {
                    continue;
                }
                if (store.find(sessionId).isEmpty()) {
                    store.forget(sessionId);
                } else if (store.tryAcquireLease(sessionId, instanceId, leaseTtl)) {
                    logger.info("[INTERACTIVE] Resuming orphan session {}", sessionId);
                    launch(sessionId);
                }
            }
        } catch (RuntimeException e) {
            logger.warn("[INTERACTIVE] Recovery skipped: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        shuttingDown = true;
        runningHere.values().forEach(SessionSink::abort);
        executor.shutdownNow();
        // Release now so another replica resumes them without waiting for the TTL.
        runningHere
                .keySet()
                .forEach(
                        sessionId -> {
                            try {
                                store.releaseLease(sessionId, instanceId);
                            } catch (RuntimeException e) {
                                logger.warn(
                                        "[INTERACTIVE] Could not release lease of {}: {}",
                                        sessionId,
                                        e.getMessage());
                            }
                        });
    }

    private void launch(String sessionId) {
        SessionSink sink = new SessionSink(sessionId);
        runningHere.put(sessionId, sink);
        executor.submit(() -> run(sessionId, sink));
    }

    void run(String sessionId, SessionSink sink) {
        try {
            Optional<InteractiveSession> found = store.find(sessionId);
            if (found.isEmpty() || found.get().status() == InteractiveStatus.FINISHED) {
                return;
            }
            sink.resumeFrom(store.eventCount(sessionId));
            finish(sessionId, sink, execute(found.get(), sink));
        } catch (RuntimeException e) {
            logger.warn(
                    "[INTERACTIVE] Session {} interrupted, it will be resumed: {}",
                    sessionId,
                    e.getMessage());
        } finally {
            release(sessionId);
        }
    }

    /** Runs the snippet: outputs become events and each readInput waits for the user. */
    private List<String> execute(InteractiveSession session, SessionSink sink) {
        String code = loadCode(session);
        if (code == null) {
            return List.of("Snippet not found");
        }
        AtomicInteger inputIndex = new AtomicInteger();
        ExecutionIO io =
                new ExecutionIO(
                        text -> sink.emit(InteractiveEventType.OUTPUT, text, List.of()),
                        prompt ->
                                session.scripted()
                                        ? scriptedInput(
                                                sink, session, prompt, inputIndex.getAndIncrement())
                                        : awaitInput(sink, prompt, inputIndex.getAndIncrement()),
                        session.envs());
        return engines.getEngine(session.language()).execute(code, session.version(), io);
    }

    private void finish(String sessionId, SessionSink sink, List<String> errors) {
        if (sink.isAborted()) {
            // Crash, shutdown or Redis failure: the session stays RUNNING and is resumed.
            return;
        }
        sink.emit(InteractiveEventType.FINISHED, null, errors);
        store.markFinished(sessionId);
    }

    private void release(String sessionId) {
        runningHere.remove(sessionId);
        try {
            store.releaseLease(sessionId, instanceId);
        } catch (RuntimeException e) {
            logger.debug("[INTERACTIVE] Lease of {} will expire by TTL", sessionId);
        }
    }

    /**
     * readInput of a test run (US #9): the request is still published (the UI shows the prompt),
     * but the answer is the test's next input, or "" when they ran out, like POST /run/test.
     */
    private String scriptedInput(
            SessionSink sink, InteractiveSession session, String prompt, int index) {
        sink.emit(InteractiveEventType.INPUT_REQUEST, prompt, List.of());
        List<String> inputs = session.scriptedInputs();
        return index < inputs.size() ? inputs.get(index) : "";
    }

    /** readInput: publishes the request and blocks the session thread until the input arrives. */
    private String awaitInput(SessionSink sink, String prompt, int index) {
        sink.emit(InteractiveEventType.INPUT_REQUEST, prompt, List.of());
        Instant deadline = Instant.now().plus(inputTimeout);
        while (true) {
            Optional<String> input = pollInput(sink, index);
            if (input.isPresent()) {
                return input.get();
            }
            if (!Instant.now().isBefore(deadline)) {
                throw new IllegalStateException(
                        "No input received in " + inputTimeout.toMinutes() + " minutes");
            }
            if (!sleep(pollInterval)) {
                throw sink.fail(new IllegalStateException("Interrupted"));
            }
        }
    }

    private Optional<String> pollInput(SessionSink sink, int index) {
        sink.checkNotAborted();
        try {
            return store.input(sink.sessionId(), index);
        } catch (RuntimeException e) {
            throw sink.fail(e);
        }
    }

    private String loadCode(InteractiveSession session) {
        ResponseEntity<String> response = assetService.getSnippet(session.snippetId());
        return response != null && response.getStatusCode().is2xxSuccessful()
                ? response.getBody()
                : null;
    }

    private InteractiveSession ownedSession(String owner, String sessionId) {
        return store.find(sessionId)
                .filter(session -> session.owner().equals(owner))
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Session not found"));
    }

    private boolean isFinished(String sessionId, List<InteractiveEvent> events) {
        if (!events.isEmpty()) {
            return events.get(events.size() - 1).type() == InteractiveEventType.FINISHED;
        }
        return store.find(sessionId)
                .map(s -> s.status() == InteractiveStatus.FINISHED)
                .orElse(true);
    }

    private static boolean sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Thrown inside the interpreter to stop a run that must be resumed later. */
    static final class SessionAbortedException extends RuntimeException {
        SessionAbortedException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Writes the session events skipping the ones a previous run already queued (replay after a
     * crash), and enforces the output limit.
     */
    final class SessionSink {
        private final String sessionId;
        private volatile boolean aborted;
        private long alreadyStored;
        private long produced;

        SessionSink(String sessionId) {
            this.sessionId = sessionId;
        }

        String sessionId() {
            return sessionId;
        }

        void resumeFrom(long storedEvents) {
            this.alreadyStored = storedEvents;
            this.produced = 0;
        }

        void emit(InteractiveEventType type, String text, List<String> errors) {
            checkNotAborted();
            if (produced++ < alreadyStored) {
                return;
            }
            if (type != InteractiveEventType.FINISHED && produced > maxEvents) {
                throw new IllegalStateException("Output limit exceeded (" + maxEvents + " events)");
            }
            try {
                store.appendEvent(sessionId, type, text, errors);
            } catch (RuntimeException e) {
                throw fail(e);
            }
        }

        void checkNotAborted() {
            if (aborted || shuttingDown) {
                throw new SessionAbortedException("Session " + sessionId + " stopped", null);
            }
        }

        SessionAbortedException fail(RuntimeException cause) {
            aborted = true;
            return new SessionAbortedException("Session " + sessionId + " lost its storage", cause);
        }

        void abort() {
            aborted = true;
        }

        boolean isAborted() {
            return aborted || shuttingDown;
        }
    }
}
