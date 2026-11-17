package com.ingsis.snippetManager.inbox;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Inbox of the automatic lint and format (US #12 and #15).
 *
 * <p>Every request is stored before it is processed. If the engine dies in the middle, the request
 * is still in the inbox and {@link #recover()} resumes it. A request received twice (the snippet
 * service sends it again when it gets no answer) is not run again: the stored answer is published
 * again. A request that keeps failing is answered FAILED after {@code maxAttempts}, so one bad
 * snippet does not block the rest.
 */
@Service
public class InboxProcessor {

    private static final Logger logger = LoggerFactory.getLogger(InboxProcessor.class);
    static final String GAVE_UP = "Could not be processed after %d attempts";

    private final InboxStore store;
    private final Map<InboxType, InboxHandler> handlers = new EnumMap<>(InboxType.class);
    private final int maxAttempts;
    private final Duration staleAfter;

    @Autowired
    public InboxProcessor(
            InboxStore store,
            List<InboxHandler> handlers,
            @Value("${inbox.max-attempts:3}") int maxAttempts,
            @Value("${inbox.stale-after-seconds:120}") long staleAfterSeconds) {
        this(store, handlers, maxAttempts, Duration.ofSeconds(staleAfterSeconds));
    }

    InboxProcessor(
            InboxStore store, List<InboxHandler> handlers, int maxAttempts, Duration staleAfter) {
        this.store = store;
        handlers.forEach(handler -> this.handlers.put(handler.type(), handler));
        this.maxAttempts = maxAttempts;
        this.staleAfter = staleAfter;
    }

    /** Entry point for a message that arrived from the stream. */
    public void receive(InboxType type, String eventId, String payload) {
        if (store.saveIfAbsent(type, eventId, payload)) {
            process(type, eventId);
            return;
        }
        Optional<InboxEntry> existing = store.find(type, eventId);
        if (existing.isPresent() && existing.get().processed()) {
            logger.info(
                    "[INBOX] {} request {} already processed: publishing its result again",
                    type,
                    eventId);
            publish(type, eventId, existing.get().result());
        } else {
            logger.info(
                    "[INBOX] {} request {} already received and still in progress", type, eventId);
        }
    }

    /** Resumes the requests that were received but never finished. */
    public void recover() {
        for (InboxType type : handlers.keySet()) {
            for (String eventId : store.unfinished(type, staleAfter)) {
                logger.warn("[INBOX] Resuming unfinished {} request {}", type, eventId);
                process(type, eventId);
            }
        }
    }

    void process(InboxType type, String eventId) {
        try {
            Optional<InboxEntry> found = store.find(type, eventId);
            if (found.isEmpty() || found.get().processed()) {
                return;
            }
            String result = run(type, found.get().payload(), store.claim(type, eventId));
            store.markProcessed(type, eventId, result);
            publish(type, eventId, result);
        } catch (Exception e) {
            logger.error(
                    "[INBOX] {} request {} failed; it stays in the inbox to be retried",
                    type,
                    eventId,
                    e);
        }
    }

    /** Runs the request, or gives up on it once it failed too many times. */
    private String run(InboxType type, String payload, int attempt) throws Exception {
        InboxHandler handler = handlers.get(type);
        return attempt > maxAttempts
                ? handler.failure(payload, String.format(GAVE_UP, maxAttempts))
                : handler.handle(payload);
    }

    /**
     * If the result cannot be published it is not lost: it is stored, and it is published again
     * when the snippet service repeats the request.
     */
    private void publish(InboxType type, String eventId, String result) {
        try {
            handlers.get(type).publish(result);
        } catch (RuntimeException e) {
            logger.error("[INBOX] Could not publish the result of {} request {}", type, eventId, e);
        }
    }
}
