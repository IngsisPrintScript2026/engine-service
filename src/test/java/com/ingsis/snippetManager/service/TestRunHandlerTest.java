package com.ingsis.snippetManager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.dto.event.test.SnippetTestStatus;
import com.ingsis.snippetManager.dto.event.test.TestRequestEvent;
import com.ingsis.snippetManager.dto.event.test.TestResultEvent;
import com.ingsis.snippetManager.dto.response.TestResponseDTO;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.messaging.producer.TestResultProducer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US #16: a test requested through Redis is run and its result published. */
class TestRunHandlerTest {

    private final SnippetRunnerService runner = mock(SnippetRunnerService.class);
    private final TestResultProducer producer = mock(TestResultProducer.class);
    private final TestRunHandler handler = new TestRunHandler(runner, producer, 0);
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
    void reportsAPassingAndAFailingTest() {
        when(runner.test(any()))
                .thenReturn(
                        new TestResponseDTO(List.of("hola"), List.of(), SnippetTestStatus.PASSED))
                .thenReturn(
                        new TestResponseDTO(
                                List.of("chau"), List.of("x"), SnippetTestStatus.FAILED));

        assertEquals(SnippetTestStatus.PASSED, handler.run(event));
        assertEquals(SnippetTestStatus.FAILED, handler.run(event));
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
}
