package com.ingsis.snippetManager.inbox;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

class InboxRecoveryTest {

    @Test
    void retriesTheUnfinishedRequests() {
        InboxProcessor processor = mock(InboxProcessor.class);
        new InboxRecovery(processor).run();
        verify(processor).recover();
    }
}
