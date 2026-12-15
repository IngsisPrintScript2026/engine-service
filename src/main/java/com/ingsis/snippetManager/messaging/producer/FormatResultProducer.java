package com.ingsis.snippetManager.messaging.producer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Sends the format results (already serialized by the inbox) back to the snippet service. */
@Component
public class FormatResultProducer {

    private final String streamKey;
    private final StringRedisTemplate redis;

    public FormatResultProducer(
            @Value("${redis.streams.formatResult}") String streamKey, StringRedisTemplate redis) {
        this.streamKey = streamKey;
        this.redis = redis;
    }

    public void emit(String jsonMessage) {
        ObjectRecord<String, String> record =
                StreamRecords.newRecord().ofObject(jsonMessage).withStreamKey(streamKey);
        redis.opsForStream().add(record);
    }
}
