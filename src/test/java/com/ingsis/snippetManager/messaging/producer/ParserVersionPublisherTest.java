package com.ingsis.snippetManager.messaging.producer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.printscript.ParserVersion;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.Record;
import org.springframework.data.redis.core.StringRedisTemplate;

class ParserVersionPublisherTest {

    private static final String STREAM = "parser-version";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class, RETURNS_DEEP_STUBS);
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void theBuildRecordsTheVersionOfTheParserItResolved() {
        String version = ParserVersion.current();

        assertTrue(version.matches("\\d+\\.\\d+.*"), "unexpected parser version: " + version);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishesTheVersionOnceInTheStream() throws Exception {
        new ParserVersionPublisher(redis, mapper, STREAM, "1.2.5").publish();

        ArgumentCaptor<Record<String, ?>> sent = ArgumentCaptor.forClass(Record.class);
        verify(redis.opsForStream()).add(sent.capture());
        ObjectRecord<String, String> record = (ObjectRecord<String, String>) sent.getValue();
        assertEquals(STREAM, record.getStream());
        JsonNode event = mapper.readTree(record.getValue());
        assertEquals("printscript", event.get("language").asText());
        assertEquals("1.2.5", event.get("version").asText());
    }

    @Test
    void anUnknownVersionIsNotPublished() {
        new ParserVersionPublisher(redis, mapper, STREAM, ParserVersion.UNKNOWN).publish();

        verifyNoInteractions(redis);
    }

    @Test
    void redisDownDoesNotBreakTheEngine() {
        when(redis.opsForStream().add(any(Record.class)))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertDoesNotThrow(
                () -> new ParserVersionPublisher(redis, mapper, STREAM, "1.2.5").publish());
    }
}
