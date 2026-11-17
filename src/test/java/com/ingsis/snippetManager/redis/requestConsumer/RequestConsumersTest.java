package com.ingsis.snippetManager.redis.requestConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.inbox.InboxProcessor;
import com.ingsis.snippetManager.inbox.InboxType;
import com.ingsis.snippetManager.redis.config.StreamNames;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import com.ingsis.snippetManager.redis.dto.testing.TestRequestEvent;
import com.ingsis.snippetManager.support.FakeRedis;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.mock.env.MockEnvironment;

/** Each request stream hands its messages to the right processor. */
class RequestConsumersTest {

    private final FakeRedis redis = new FakeRedis();
    private final ObjectMapper mapper = new ObjectMapper();
    private final InboxProcessor inbox = mock(InboxProcessor.class);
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
    void lintAndFormatRequestsGoToTheInboxUnderTheirEventId() {
        String eventId = UUID.randomUUID().toString();
        new LintRequestConsumer(names, redis.template, inbox, mapper)
                .onMessage(message("{\"eventId\":\"" + eventId + "\"}"));
        new FormatRequestConsumer(names, redis.template, inbox, mapper)
                .onMessage(message("{\"sin\":\"id\"}"));

        verify(inbox, timeout(2000)).receive(eq(InboxType.LINT), eq(eventId), any());
        verify(inbox, timeout(2000)).receive(eq(InboxType.FORMAT), eq("record-1-0"), any());
        LintRequestConsumer lint = new LintRequestConsumer(names, redis.template, inbox, mapper);
        FormatRequestConsumer format =
                new FormatRequestConsumer(names, redis.template, inbox, mapper);
        org.junit.jupiter.api.Assertions.assertNotNull(lint.options());
        org.junit.jupiter.api.Assertions.assertNotNull(format.options());
        lint.shutdown();
        format.shutdown();
    }

    @Test
    void eventIdsFallBackToTheRecordId() {
        assertEquals("record-1-0", InboxEventIds.of(mapper, message("no es json")));
        assertEquals("record-1-0", InboxEventIds.of(mapper, message("{\"eventId\":null}")));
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
        verify(handler).failed(eq(event), any());

        consumer.process(message("no es json"));
        verify(handler, never()).failed(eq(null), any());
        consumer.onMessage(message("no es json"));
        consumer.shutdown();
    }
}
