package com.ingsis.snippetManager.messaging.producer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Sends the lint results (already serialized by the inbox) back to the snippet service. */
@Component
public class LintResultProducer {

    private final String streamKey;
    private final StringRedisTemplate redis;

    public LintResultProducer(
            @Value("${redis.streams.lintResult}") String streamKey, StringRedisTemplate redis) {
        this.streamKey = streamKey;
        this.redis = redis;
    }

    public void emit(String jsonMessage) {
        ObjectRecord<String, String> record =
                StreamRecords.newRecord().ofObject(jsonMessage).withStreamKey(streamKey);
        redis.opsForStream().add(record);
    }
}
