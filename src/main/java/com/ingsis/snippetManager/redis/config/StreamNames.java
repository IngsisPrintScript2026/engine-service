package com.ingsis.snippetManager.redis.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Names of the Redis streams and consumer groups, from {@code redis.streams.*} / {@code
 * redis.groups.*}.
 */
@Component
public class StreamNames {

    private final Environment environment;

    public StreamNames(Environment environment) {
        this.environment = environment;
    }

    public String stream(String key) {
        return environment.getRequiredProperty("redis.streams." + key);
    }

    public String group(String key) {
        return environment.getRequiredProperty("redis.groups." + key);
    }
}
