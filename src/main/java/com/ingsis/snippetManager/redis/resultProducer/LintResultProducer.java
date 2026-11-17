package com.ingsis.snippetManager.redis.resultProducer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.redis.dto.lint.LintResultEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class LintResultProducer {

    private static final Logger logger = LoggerFactory.getLogger(LintResultProducer.class);

    private final String streamKey;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public LintResultProducer(
            @Value("${redis.streams.lintResult}") String streamKey,
            StringRedisTemplate redis,
            ObjectMapper objectMapper) {
        this.streamKey = streamKey;
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public void emit(String jsonMessage) {
        ObjectRecord<String, String> record =
                StreamRecords.newRecord().ofObject(jsonMessage).withStreamKey(streamKey);
        redis.opsForStream().add(record);
    }

    public void publish(LintResultEvent event) {
        try {
            String json = objectMapper.writeValueAsString(event);

            logger.info("Publishing LintResultEvent for Snippet({})", event.snippetId());

            emit(json);

        } catch (Exception ex) {
            logger.error("Error publishing LintResultEvent", ex);
        }
    }
}
