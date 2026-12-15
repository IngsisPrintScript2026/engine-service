package com.ingsis.snippetManager.messaging.producer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.dto.event.test.SnippetTestStatus;
import com.ingsis.snippetManager.dto.event.test.TestResultEvent;
import com.ingsis.snippetManager.support.FakeRedis;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.Record;

/** Results go back to the snippet service through their Redis streams. */
class ResultProducersTest {

    private final FakeRedis redis = new FakeRedis();
    private final ObjectMapper mapper = new ObjectMapper();
    private final UUID id = UUID.randomUUID();

    @Test
    void publishEachResultOnItsStream() {
        new FormatResultProducer("format-result", redis.template).emit("{}");
        new LintResultProducer("lint-result", redis.template).emit("{}");
        new TestResultProducer("test-result", redis.template, mapper)
                .publish(new TestResultEvent("ana", id, id, SnippetTestStatus.PASSED));

        verify(redis.streams, org.mockito.Mockito.times(3)).add(any(Record.class));
    }

    @Test
    void aResultThatCannotBeSerializedIsNotPublished() throws JsonProcessingException {
        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any())).thenThrow(new JsonProcessingException("x") {});

        new TestResultProducer("s", redis.template, broken)
                .publish(new TestResultEvent("ana", id, id, SnippetTestStatus.FAILED));

        verify(redis.streams, never()).add(any(Record.class));
    }
}
