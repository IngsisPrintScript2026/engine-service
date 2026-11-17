package com.ingsis.snippetManager.redis.requestConsumer;

import com.ingsis.snippetManager.engine.SnippetRunnerService;
import com.ingsis.snippetManager.engine.dto.request.TestRequestDTO;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import com.ingsis.snippetManager.redis.dto.testing.TestRequestEvent;
import com.ingsis.snippetManager.redis.dto.testing.TestResultEvent;
import com.ingsis.snippetManager.redis.resultProducer.TestResultProducer;
import com.ingsis.snippetManager.status.SnippetStatusService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Runs a test requested through Redis (US #16), records its status and publishes the result,
 * retrying the publication a few times.
 */
@Component
public class TestRunHandler {

    private static final Logger logger = LoggerFactory.getLogger(TestRunHandler.class);
    private static final int PUBLISH_ATTEMPTS = 3;

    private final SnippetRunnerService service;
    private final TestResultProducer producer;
    private final SnippetStatusService statusService;
    private final long retryBackoffMillis;

    @Autowired
    public TestRunHandler(
            SnippetRunnerService service,
            TestResultProducer producer,
            SnippetStatusService statusService) {
        this(service, producer, statusService, 1000L);
    }

    TestRunHandler(
            SnippetRunnerService service,
            TestResultProducer producer,
            SnippetStatusService statusService,
            long retryBackoffMillis) {
        this.service = service;
        this.producer = producer;
        this.statusService = statusService;
        this.retryBackoffMillis = retryBackoffMillis;
    }

    /** Runs the test and returns whether it passed. */
    public SnippetTestStatus run(TestRequestEvent event) {
        UUID snippetId = event.snippetId();
        logger.info("[TEST] Processing Snippet({}) Test({})", snippetId, event.testId());
        statusService.markTestPending(snippetId);
        boolean passed = service.test(toDto(event)).status() == SnippetTestStatus.PASSED;
        if (passed) {
            statusService.markTested(snippetId);
            return SnippetTestStatus.PASSED;
        }
        statusService.markTestFailed(snippetId, "TEST_FAILED");
        return SnippetTestStatus.FAILED;
    }

    private static TestRequestDTO toDto(TestRequestEvent event) {
        return new TestRequestDTO(
                event.snippetId(),
                event.inputs(),
                event.expectedOutputs(),
                event.language(),
                event.version(),
                event.envs());
    }

    public void publish(TestRequestEvent event, SnippetTestStatus status) {
        TestResultEvent result =
                new TestResultEvent(event.ownerId(), event.testId(), event.snippetId(), status);
        for (int attempt = 1; attempt <= PUBLISH_ATTEMPTS; attempt++) {
            if (tryPublish(result, attempt)) {
                return;
            }
        }
        logger.error(
                "[TEST] Result publish FAILED after {} retries for Snippet({})",
                PUBLISH_ATTEMPTS,
                event.snippetId());
    }

    public void failed(TestRequestEvent event, Exception error) {
        statusService.markTestFailed(
                event.snippetId(), "EXCEPTION: " + error.getClass().getSimpleName());
    }

    private boolean tryPublish(TestResultEvent result, int attempt) {
        try {
            producer.publish(result);
            return true;
        } catch (RuntimeException e) {
            logger.warn(
                    "[TEST] Publish retry {} failed for Snippet({})", attempt, result.snippetId());
            pause(retryBackoffMillis * attempt);
            return false;
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
