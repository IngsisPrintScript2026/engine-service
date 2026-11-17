package com.ingsis.snippetManager.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ingsis.snippetManager.redis.dto.format.FormatStatus;
import com.ingsis.snippetManager.support.FakeRedis;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The engine keeps the last lint/format/test status of each snippet in Redis. */
class SnippetStatusTest {

    private final FakeRedis redis = new FakeRedis();
    private final RedisSnippetStatusRepository repo =
            new RedisSnippetStatusRepository(redis.template);
    private final SnippetStatusServiceImpl service = new SnippetStatusServiceImpl(repo);
    private final UUID id = UUID.randomUUID();

    @Test
    void formatGoesFromPendingToItsResult() {
        assertTrue(repo.find(id).isEmpty());
        service.markFormatPending(id);
        assertEquals(Optional.of(FormatStatus.PENDING), repo.find(id));
        service.markFormatted(id);
        assertEquals(Optional.of(FormatStatus.PASSED), repo.find(id));
        service.markFormatFailed(id, "x");
        assertEquals(Map.of(id, FormatStatus.FAILED), repo.findAll());
    }

    @Test
    void lintAndTestsAreRecordedToo() {
        service.markLintPending(id);
        assertEquals("PENDING", redis.values.values().iterator().next());
        service.markLinted(id);
        service.markLintFailed(id, "x");
        service.markTestPending(id);
        service.markTested(id);
        assertEquals(Optional.of(FormatStatus.PASSED), repo.find(id));
        service.markTestFailed(id, "x");
        assertEquals(Optional.of(FormatStatus.FAILED), repo.find(id));
    }
}
