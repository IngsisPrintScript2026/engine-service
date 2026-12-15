package com.ingsis.snippetManager.config.redis;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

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
