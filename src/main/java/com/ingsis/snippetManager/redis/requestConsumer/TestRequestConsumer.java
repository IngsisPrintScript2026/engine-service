package com.ingsis.snippetManager.redis.requestConsumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.redis.config.StreamNames;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import com.ingsis.snippetManager.redis.dto.testing.TestRequestEvent;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.austral.ingsis.redis.RedisStreamConsumer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamReceiver;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class TestRequestConsumer extends RedisStreamConsumer<String> {

    private static final Logger logger = LoggerFactory.getLogger(TestRequestConsumer.class);

    private final TestRunHandler handler;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newFixedThreadPool(10);
    private final StringRedisTemplate redisTemplate;

    public TestRequestConsumer(
            StreamNames names,
            StringRedisTemplate redisTemplate,
            TestRunHandler handler,
            ObjectMapper objectMapper) {
        super(names.stream("testRequest"), names.group("test"), redisTemplate);
        this.redisTemplate = redisTemplate;
        this.handler = handler;
        this.objectMapper = objectMapper;
    }

    @Override
    public void onMessage(@NotNull ObjectRecord<String, String> record) {
        executor.submit(() -> process(record));
    }

    void process(ObjectRecord<String, String> record) {
        TestRequestEvent event = null;
        try {
            event = objectMapper.readValue(record.getValue(), TestRequestEvent.class);
            SnippetTestStatus status = handler.run(event);
            redisTemplate.opsForStream().acknowledge(getStreamKey(), getGroupId(), record.getId());
            handler.publish(event, status);
        } catch (Exception e) {
            logger.error("[TEST] Fatal error processing record", e);
            if (event != null) {
                handler.failed(event, e);
            }
        }
    }

    @Override
    public @NotNull StreamReceiver.StreamReceiverOptions<String, ObjectRecord<String, String>>
            options() {
        return StreamReceiver.StreamReceiverOptions.builder()
                .pollTimeout(java.time.Duration.ofSeconds(10))
                .targetType(String.class)
                .build();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }
}
