package com.ingsis.snippetManager.redis.requestConsumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.inbox.InboxProcessor;
import com.ingsis.snippetManager.inbox.InboxType;
import com.ingsis.snippetManager.redis.config.StreamNames;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.austral.ingsis.redis.RedisStreamConsumer;
import org.jetbrains.annotations.NotNull;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamReceiver;
import org.springframework.stereotype.Component;
import result.Result;

/**
 * Receives the lint requests (US #15). The stream acknowledges a message as soon as it is
 * delivered, so the request is handed to the inbox, which stores it before running it: nothing is
 * lost if the engine stops in the middle.
 */
@Component
@Profile("!test")
public class LintRequestConsumer extends RedisStreamConsumer<String> {

    private final InboxProcessor inbox;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newFixedThreadPool(10);

    public LintRequestConsumer(
            StreamNames names,
            StringRedisTemplate redisTemplate,
            InboxProcessor inbox,
            ObjectMapper objectMapper) {
        super(names.stream("lintRequest"), names.group("lint"), redisTemplate);
        this.inbox = inbox;
        this.objectMapper = objectMapper;
    }

    @Override
    public void onMessage(@NotNull ObjectRecord<String, String> record) {
        executor.submit(
                () ->
                        inbox.receive(
                                InboxType.LINT,
                                InboxEventIds.of(objectMapper, record),
                                record.getValue()));
    }

    /**
     * PrintScript's LintService reports one violation per line (rule + position); a parse error is
     * a single message. Sent to snippet-service for US #6.
     */
    public static List<String> violationsOf(Result<String> response) {
        String error = Results.errorOrNull(response);
        if (error == null || error.isBlank()) {
            return List.of();
        }
        return error.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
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
