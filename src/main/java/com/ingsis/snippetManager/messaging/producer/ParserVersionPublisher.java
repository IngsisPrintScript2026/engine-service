package com.ingsis.snippetManager.messaging.producer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.printscript.ParserVersion;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes, once at startup, the PrintScript version this engine runs. A new package reaches the
 * engine with a new deploy; the snippet service consumes the event and revalidates every snippet
 * when the version is new to it.
 */
@Component
@Profile("!test")
public class ParserVersionPublisher {

    private static final Logger logger = LoggerFactory.getLogger(ParserVersionPublisher.class);
    static final String LANGUAGE = "printscript";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String stream;
    private final String version;

    @Autowired
    public ParserVersionPublisher(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            @Value("${redis.streams.parserVersion}") String stream) {
        this(redis, objectMapper, stream, ParserVersion.current());
    }

    ParserVersionPublisher(
            StringRedisTemplate redis, ObjectMapper objectMapper, String stream, String version) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.stream = stream;
        this.version = version;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void publish() {
        if (ParserVersion.UNKNOWN.equals(version)) {
            logger.warn("Parser version unknown: not published");
            return;
        }
        try {
            String json =
                    objectMapper.writeValueAsString(
                            Map.of("language", LANGUAGE, "version", version));
            redis.opsForStream()
                    .add(StreamRecords.newRecord().ofObject(json).withStreamKey(stream));
            logger.info("Parser version published: {}", version);
        } catch (Exception e) {
            logger.warn("Could not publish the parser version: {}", e.getMessage());
        }
    }
}
