package com.ingsis.snippetManager.inbox;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Inbox on Redis (the engine has no database): a hash per request plus a sorted set of the
 * unfinished ones, scored by the time of their last attempt.
 */
@Component
public class RedisInboxStore implements InboxStore {

    private static final String PAYLOAD = "payload";
    private static final String ATTEMPTS = "attempts";
    private static final String RESULT = "result";

    private final StringRedisTemplate redis;
    private final Duration processedTtl;

    public RedisInboxStore(
            StringRedisTemplate redis,
            @Value("${inbox.processed-ttl-hours:24}") long processedTtlHours) {
        this.redis = redis;
        this.processedTtl = Duration.ofHours(processedTtlHours);
    }

    private static String key(InboxType type, String eventId) {
        return "inbox:" + type.name().toLowerCase() + ":" + eventId;
    }

    private static String unfinishedKey(InboxType type) {
        return "inbox:" + type.name().toLowerCase() + ":unfinished";
    }

    @Override
    public boolean saveIfAbsent(InboxType type, String eventId, String payload) {
        boolean created =
                Boolean.TRUE.equals(
                        redis.opsForHash().putIfAbsent(key(type, eventId), PAYLOAD, payload));
        if (created) {
            redis.opsForZSet().add(unfinishedKey(type), eventId, System.currentTimeMillis());
        }
        return created;
    }

    @Override
    public Optional<InboxEntry> find(InboxType type, String eventId) {
        Map<Object, Object> fields = redis.opsForHash().entries(key(type, eventId));
        Object payload = fields.get(PAYLOAD);
        if (payload == null) {
            return Optional.empty();
        }
        Object attempts = fields.get(ATTEMPTS);
        Object result = fields.get(RESULT);
        return Optional.of(
                new InboxEntry(
                        eventId,
                        type,
                        payload.toString(),
                        attempts == null ? 0 : Integer.parseInt(attempts.toString()),
                        result == null ? null : result.toString()));
    }

    @Override
    public int claim(InboxType type, String eventId) {
        Long attempts = redis.opsForHash().increment(key(type, eventId), ATTEMPTS, 1);
        redis.opsForZSet().add(unfinishedKey(type), eventId, System.currentTimeMillis());
        return attempts == null ? 1 : attempts.intValue();
    }

    @Override
    public void markProcessed(InboxType type, String eventId, String result) {
        redis.opsForHash().put(key(type, eventId), RESULT, result);
        redis.expire(key(type, eventId), processedTtl);
        redis.opsForZSet().remove(unfinishedKey(type), eventId);
    }

    @Override
    public List<String> unfinished(InboxType type, Duration olderThan) {
        double limit = System.currentTimeMillis() - olderThan.toMillis();
        Set<String> ids = redis.opsForZSet().rangeByScore(unfinishedKey(type), 0, limit);
        return ids == null ? List.of() : List.copyOf(ids);
    }
}
