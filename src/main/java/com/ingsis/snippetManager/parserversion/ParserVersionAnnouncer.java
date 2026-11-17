package com.ingsis.snippetManager.parserversion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Publishes the parser version in Redis. The snippet service compares it with the one its snippets
 * were validated against and revalidates them all when a new engine (with a new parser) is
 * deployed.
 */
@Component
@Profile("!test")
public class ParserVersionAnnouncer {

    private static final Logger logger = LoggerFactory.getLogger(ParserVersionAnnouncer.class);
    private static final String DELAY = "${parser.announce-delay-ms:60000}";

    private final StringRedisTemplate redis;
    private final String versionKey;
    private final String version;
    private boolean announced;

    @Autowired
    public ParserVersionAnnouncer(
            StringRedisTemplate redis,
            @Value("${parser.version-key:printscript:parser-version}") String versionKey) {
        this(redis, versionKey, ParserVersion.current());
    }

    ParserVersionAnnouncer(StringRedisTemplate redis, String versionKey, String version) {
        this.redis = redis;
        this.versionKey = versionKey;
        this.version = version;
    }

    /** Repeated so the key comes back if Redis is restarted without its data. */
    @Scheduled(fixedDelayString = DELAY)
    public void announce() {
        if (ParserVersion.UNKNOWN.equals(version)) {
            return;
        }
        try {
            redis.opsForValue().set(versionKey, version);
            if (!announced) {
                logger.info("Parser version announced: {}", version);
                announced = true;
            }
        } catch (RuntimeException e) {
            logger.warn("Could not announce the parser version: {}", e.getMessage());
        }
    }
}
