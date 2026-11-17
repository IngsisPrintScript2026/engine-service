package com.ingsis.snippetManager.interactive;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Limits of the interactive execution (US #10), from {@code interactive.*}.
 *
 * @param maxSessions sessions that run at the same time on this instance
 * @param leaseTtl how long a session stays owned by an instance without a heartbeat
 * @param inputTimeout how long readInput waits for the user
 * @param pollInterval how often a waiting session checks for its input
 * @param maxEvents output events kept per session
 */
@ConfigurationProperties("interactive")
public record InteractiveSettings(
        @DefaultValue("50") int maxSessions,
        @DefaultValue("PT15S") Duration leaseTtl,
        @DefaultValue("PT10M") Duration inputTimeout,
        @DefaultValue("PT0.2S") Duration pollInterval,
        @DefaultValue("10000") int maxEvents) {}
