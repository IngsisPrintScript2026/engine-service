package com.ingsis.snippetManager.interactive;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("interactive")
public record InteractiveSettings(
        @DefaultValue("50") int maxSessions,
        @DefaultValue("PT15S") Duration leaseTtl,
        @DefaultValue("PT10M") Duration inputTimeout,
        @DefaultValue("PT0.2S") Duration pollInterval,
        @DefaultValue("10000") int maxEvents) {}
