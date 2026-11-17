package com.ingsis.snippetManager.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * US #12 and #15: a request is stored before it runs, so the engine resumes it after a failure,
 * never runs it twice and skips the one that keeps failing.
 */
class InboxProcessorTest {

    private static final int MAX_ATTEMPTS = 3;

    private final InMemoryInboxStore store = new InMemoryInboxStore();
    private final FakeHandler handler = new FakeHandler();
    private final InboxProcessor processor = newProcessor();

    /** A new processor over the same store is the engine after a restart. */
    private InboxProcessor newProcessor() {
        return new InboxProcessor(store, List.of(handler), MAX_ATTEMPTS, Duration.ofSeconds(120));
    }

    @Test
    void aRequestIsStoredRunAndAnswered() {
        processor.receive(InboxType.LINT, "e1", "snippet-1");

        assertEquals(List.of("snippet-1"), handler.handled);
        assertEquals(List.of("done:snippet-1"), handler.published);
        assertTrue(store.find(InboxType.LINT, "e1").orElseThrow().processed());
    }

    @Test
    void aRepeatedRequestIsNotRunAgainButItsResultIsPublishedAgain() {
        processor.receive(InboxType.LINT, "e1", "snippet-1");
        processor.receive(InboxType.LINT, "e1", "snippet-1");

        assertEquals(List.of("snippet-1"), handler.handled);
        assertEquals(List.of("done:snippet-1", "done:snippet-1"), handler.published);
    }

    @Test
    void aRequestThatFailedStaysInTheInboxAndIsResumedByTheRecovery() {
        handler.failing = true;
        processor.receive(InboxType.LINT, "e1", "snippet-1");
        assertFalse(store.find(InboxType.LINT, "e1").orElseThrow().processed());
        assertEquals(List.of(), handler.published);

        handler.failing = false;
        newProcessor().recover();

        assertEquals(List.of("done:snippet-1"), handler.published);
        assertTrue(store.find(InboxType.LINT, "e1").orElseThrow().processed());
    }

    @Test
    void aRequestReceivedBeforeACrashIsResumedAfterTheRestart() {
        store.saveIfAbsent(InboxType.LINT, "e1", "snippet-1");

        newProcessor().recover();

        assertEquals(List.of("snippet-1"), handler.handled);
        assertEquals(List.of("done:snippet-1"), handler.published);
    }

    @Test
    void aRequestThatKeepsFailingIsAnsweredFailedAndTheOthersContinue() {
        handler.poison = "snippet-bad";
        processor.receive(InboxType.LINT, "bad", "snippet-bad");
        processor.receive(InboxType.LINT, "good", "snippet-good");
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            processor.recover();
        }

        String gaveUp = String.format(InboxProcessor.GAVE_UP, MAX_ATTEMPTS);
        assertEquals(
                List.of("done:snippet-good", "failed:snippet-bad:" + gaveUp), handler.published);
        assertTrue(store.find(InboxType.LINT, "bad").orElseThrow().processed());

        processor.recover();
        assertEquals(2, handler.published.size());
    }

    @Test
    void aResultThatCouldNotBePublishedIsKeptAndSentWhenTheRequestIsRepeated() {
        handler.publishDown = true;
        processor.receive(InboxType.LINT, "e1", "snippet-1");
        assertEquals(List.of(), handler.published);

        handler.publishDown = false;
        processor.receive(InboxType.LINT, "e1", "snippet-1");

        assertEquals(List.of("snippet-1"), handler.handled);
        assertEquals(List.of("done:snippet-1"), handler.published);
    }

    private static final class FakeHandler implements InboxHandler {

        final List<String> handled = new ArrayList<>();
        final List<String> published = new ArrayList<>();
        boolean failing;
        boolean publishDown;
        String poison;

        @Override
        public InboxType type() {
            return InboxType.LINT;
        }

        @Override
        public String handle(String payload) {
            if (failing || payload.equals(poison)) {
                throw new IllegalStateException("engine failure");
            }
            handled.add(payload);
            return "done:" + payload;
        }

        @Override
        public String failure(String payload, String reason) {
            return "failed:" + payload + ":" + reason;
        }

        @Override
        public void publish(String result) {
            if (publishDown) {
                throw new IllegalStateException("redis down");
            }
            published.add(result);
        }
    }
}
