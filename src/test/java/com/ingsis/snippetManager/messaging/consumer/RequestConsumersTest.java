package com.ingsis.snippetManager.messaging.consumer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.config.redis.StreamNames;
import com.ingsis.snippetManager.dto.event.test.SnippetTestStatus;
import com.ingsis.snippetManager.dto.event.test.TestRequestEvent;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.service.FormatRunHandler;
import com.ingsis.snippetManager.service.LintRunHandler;
import com.ingsis.snippetManager.service.TestRunHandler;
import com.ingsis.snippetManager.support.FakeRedis;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.mock.env.MockEnvironment;

class RequestConsumersTest {

    private final FakeRedis redis = new FakeRedis();
    private final ObjectMapper mapper = new ObjectMapper();
    private final LintRunHandler lintHandler = mock(LintRunHandler.class);
    private final FormatRunHandler formatHandler = mock(FormatRunHandler.class);
    private final StreamNames names =
            new StreamNames(
                    new MockEnvironment()
                            .withProperty("redis.streams.lintRequest", "lint-req")
                            .withProperty("redis.streams.formatRequest", "format-req")
                            .withProperty("redis.streams.testRequest", "test-req")
                            .withProperty("redis.groups.lint", "lint")
                            .withProperty("redis.groups.format", "format")
                            .withProperty("redis.groups.test", "test"));

    private static ObjectRecord<String, String> message(String json) {
        return StreamRecords.newRecord().in("stream").withId(RecordId.of("1-0")).ofObject(json);
    }

    @Test
    void lintAndFormatRequestsGoToTheirHandler() throws Exception {
        LintRequestConsumer lint = new LintRequestConsumer(names, redis.template, lintHandler);
        FormatRequestConsumer format =
                new FormatRequestConsumer(names, redis.template, formatHandler);

        lint.onMessage(message("{\"lint\":1}"));
        format.onMessage(message("{\"format\":1}"));

        verify(lintHandler, timeout(2000)).run("{\"lint\":1}");
        verify(formatHandler, timeout(2000)).run("{\"format\":1}");
        assertNotNull(lint.options());
        assertNotNull(format.options());
        lint.shutdown();
        format.shutdown();
    }

    @Test
    void aFailingRequestIsLoggedAndLeftToTheOutbox() throws Exception {
        doThrow(new IllegalStateException("boom")).when(lintHandler).run(any());
        doThrow(new IllegalStateException("boom")).when(formatHandler).run(any());

        new LintRequestConsumer(names, redis.template, lintHandler).process(message("{}"));
        new FormatRequestConsumer(names, redis.template, formatHandler).process(message("{}"));

        verify(lintHandler).run("{}");
        verify(formatHandler).run("{}");
    }

    @Test
    void testRequestsAreRunAcknowledgedAndPublished() throws Exception {
        TestRunHandler handler = mock(TestRunHandler.class);
        TestRequestConsumer consumer =
                new TestRequestConsumer(names, redis.template, handler, mapper);
        TestRequestEvent event =
                new TestRequestEvent(
                        "ana",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        SupportedLanguage.PRINTSCRIPT,
                        "1.0",
                        List.of(),
                        List.of(),
                        Map.of());
        when(handler.run(any())).thenReturn(SnippetTestStatus.PASSED);

        consumer.process(message(mapper.writeValueAsString(event)));
        verify(handler).publish(event, SnippetTestStatus.PASSED);

        when(handler.run(any())).thenThrow(new IllegalStateException("boom"));
        consumer.process(message(mapper.writeValueAsString(event)));
        consumer.process(message("no es json"));
        verify(handler, times(1)).publish(any(), any());
        consumer.onMessage(message("no es json"));
        consumer.shutdown();
    }
}
