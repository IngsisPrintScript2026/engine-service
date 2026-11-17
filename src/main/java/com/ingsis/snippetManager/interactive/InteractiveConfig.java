package com.ingsis.snippetManager.interactive;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Lease heartbeat and recovery of orphan sessions run on a schedule. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(InteractiveSettings.class)
public class InteractiveConfig {}
