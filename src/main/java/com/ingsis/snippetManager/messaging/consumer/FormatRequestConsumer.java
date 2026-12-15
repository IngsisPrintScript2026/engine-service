package com.ingsis.snippetManager.messaging.consumer;

import com.ingsis.snippetManager.config.redis.StreamNames;
import com.ingsis.snippetManager.service.FormatRunHandler;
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
public class FormatRequestConsumer extends RedisStreamConsumer<String> {

    private static final Logger logger = LoggerFactory.getLogger(FormatRequestConsumer.class);

    private final FormatRunHandler handler;
    private final ExecutorService executor = Executors.newFixedThreadPool(10);

    public FormatRequestConsumer(
            StreamNames names, StringRedisTemplate redisTemplate, FormatRunHandler handler) {
        super(names.stream("formatRequest"), names.group("format"), redisTemplate);
        this.handler = handler;
    }

    @Override
    public void onMessage(@NotNull ObjectRecord<String, String> record) {
        executor.submit(() -> process(record));
    }

    void process(ObjectRecord<String, String> record) {
        try {
            handler.run(record.getValue());
        } catch (Exception e) {
            logger.error("[FORMAT] Could not process record {}", record.getId(), e);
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
