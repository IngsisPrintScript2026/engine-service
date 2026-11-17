package com.ingsis.snippetManager.parserversion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class ParserVersionAnnouncerTest {

    private static final String KEY = "printscript:parser-version";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    @Test
    void theBuildRecordsTheVersionOfTheParserItResolved() {
        String version = ParserVersion.current();

        assertTrue(version.matches("\\d+\\.\\d+.*"), "unexpected parser version: " + version);
    }

    @Test
    void announcesTheVersionInRedis() {
        when(redis.opsForValue()).thenReturn(values);

        new ParserVersionAnnouncer(redis, KEY, "1.2.5").announce();

        verify(values).set(KEY, "1.2.5");
    }

    @Test
    void anUnknownVersionIsNotAnnounced() {
        new ParserVersionAnnouncer(redis, KEY, ParserVersion.UNKNOWN).announce();

        verifyNoInteractions(redis);
    }

    @Test
    void redisDownDoesNotBreakTheEngine() {
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("down"));

        assertDoesNotThrow(() -> new ParserVersionAnnouncer(redis, KEY, "1.2.5").announce());
    }
}
