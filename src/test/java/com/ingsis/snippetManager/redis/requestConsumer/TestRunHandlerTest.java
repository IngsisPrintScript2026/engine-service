package com.ingsis.snippetManager.redis.requestConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.engine.SnippetRunnerService;
import com.ingsis.snippetManager.engine.dto.response.TestResponseDTO;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import com.ingsis.snippetManager.redis.dto.testing.TestRequestEvent;
import com.ingsis.snippetManager.redis.dto.testing.TestResultEvent;
import com.ingsis.snippetManager.redis.resultProducer.TestResultProducer;
import com.ingsis.snippetManager.status.SnippetStatusService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US #16: a test requested through Redis is run, recorded and its result published. */
class TestRunHandlerTest {

    private final SnippetRunnerService runner = mock(SnippetRunnerService.class);
    private final TestResultProducer producer = mock(TestResultProducer.class);
    private final SnippetStatusService status = mock(SnippetStatusService.class);
    private final TestRunHandler handler = new TestRunHandler(runner, producer, status, 0);
    private final TestRequestEvent event =
            new TestRequestEvent(
                    "ana",
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    SupportedLanguage.PRINTSCRIPT,
                    "1.0",
                    List.of(),
                    List.of("hola"),
                    Map.of());

    @Test
    void recordsAPassingAndAFailingTest() {
        when(runner.test(any()))
                .thenReturn(
                        new TestResponseDTO(List.of("hola"), List.of(), SnippetTestStatus.PASSED))
                .thenReturn(
                        new TestResponseDTO(
                                List.of("chau"), List.of("x"), SnippetTestStatus.FAILED));

        assertEquals(SnippetTestStatus.PASSED, handler.run(event));
        verify(status).markTested(event.snippetId());
        assertEquals(SnippetTestStatus.FAILED, handler.run(event));
        verify(status).markTestFailed(event.snippetId(), "TEST_FAILED");
    }

    @Test
    void retriesThePublicationAndGivesUpAfterThree() {
        doThrow(new RuntimeException("redis caído")).when(producer).publish(any());
        handler.publish(event, SnippetTestStatus.PASSED);
        verify(producer, times(3)).publish(any(TestResultEvent.class));
    }

    @Test
    void publishesOnceWhenRedisAnswers() {
        handler.publish(event, SnippetTestStatus.FAILED);
        verify(producer)
                .publish(
                        new TestResultEvent(
                                "ana",
                                event.testId(),
                                event.snippetId(),
                                SnippetTestStatus.FAILED));
    }

    @Test
    void marksTheTestFailedOnAnUnexpectedError() {
        handler.failed(event, new IllegalStateException("boom"));
        verify(status).markTestFailed(eq(event.snippetId()), anyString());
    }
}
