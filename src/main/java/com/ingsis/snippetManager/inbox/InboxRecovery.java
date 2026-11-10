package com.ingsis.snippetManager.inbox;

import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically resumes the unfinished requests of the inbox. */
@Component
@Profile("!test")
public class InboxRecovery {

    private static final String INITIAL_DELAY = "${inbox.recovery-initial-delay-ms:5000}";
    private static final String DELAY = "${inbox.recovery-delay-ms:30000}";

    private final InboxProcessor processor;

    public InboxRecovery(InboxProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(initialDelayString = INITIAL_DELAY, fixedDelayString = DELAY)
    public void run() {
        processor.recover();
    }
}
