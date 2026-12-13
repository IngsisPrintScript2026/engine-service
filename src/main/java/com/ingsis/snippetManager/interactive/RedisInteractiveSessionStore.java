package com.ingsis.snippetManager.interactive;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Keys per session (all with TTL, refreshed on every write):
 *
 * <ul>
 *   <li>{@code interactive:<id>:meta} hash with the session data
 *   <li>{@code interactive:<id>:events} list of JSON events (index = seq)
 *   <li>{@code interactive:<id>:inputs} list of the inputs, in order
 *   <li>{@code interactive:<id>:lease} instance running the session
 * </ul>
 *
 * and the set {@code interactive:running} with the sessions not finished yet.
 */
@Component
public class RedisInteractiveSessionStore implements InteractiveSessionStore {

    private static final String RUNNING = "interactive:running";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final Duration ttl;

    public RedisInteractiveSessionStore(
            StringRedisTemplate redis,
            ObjectMapper mapper,
            @Value("${interactive.session-ttl:PT1H}") Duration ttl) {
        this.redis = redis;
        this.mapper = mapper;
        this.ttl = ttl;
    }

    @Override
    public void create(InteractiveSession session) {
        Map<String, String> meta = new HashMap<>();
        meta.put("owner", session.owner());
        meta.put("snippetId", session.snippetId().toString());
        meta.put("language", session.language().name());
        meta.put("version", session.version());
        meta.put("envs", write(session.envs() == null ? Map.of() : session.envs()));
        meta.put("status", session.status().name());
        if (session.scripted()) {
            meta.put("inputs", write(session.scriptedInputs()));
        }
        redis.opsForHash().putAll(key(session.id(), "meta"), meta);
        touch(session.id());
        redis.opsForSet().add(RUNNING, session.id());
    }

    @Override
    public Optional<InteractiveSession> find(String sessionId) {
        Map<Object, Object> meta = redis.opsForHash().entries(key(sessionId, "meta"));
        if (meta.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> envs =
                read((String) meta.get("envs"), new TypeReference<Map<String, String>>() {});
        return Optional.of(
                new InteractiveSession(
                        sessionId,
                        (String) meta.get("owner"),
                        UUID.fromString((String) meta.get("snippetId")),
                        SupportedLanguage.valueOf((String) meta.get("language")),
                        (String) meta.get("version"),
                        envs,
                        InteractiveStatus.valueOf((String) meta.get("status")),
                        scriptedInputs((String) meta.get("inputs"))));
    }

    private List<String> scriptedInputs(String json) {
        return json == null ? null : read(json, new TypeReference<List<String>>() {});
    }

    @Override
    public void markFinished(String sessionId) {
        redis.opsForHash().put(key(sessionId, "meta"), "status", InteractiveStatus.FINISHED.name());
        redis.opsForSet().remove(RUNNING, sessionId);
        touch(sessionId);
    }

    @Override
    public long appendEvent(
            String sessionId, InteractiveEventType type, String text, List<String> errors) {
        String eventsKey = key(sessionId, "events");
        long seq = Objects.requireNonNullElse(redis.opsForList().size(eventsKey), 0L);
        redis.opsForList()
                .rightPush(
                        eventsKey,
                        write(
                                new InteractiveEvent(
                                        seq, type, text, errors == null ? List.of() : errors)));
        touch(sessionId);
        return seq;
    }

    @Override
    public long eventCount(String sessionId) {
        return Objects.requireNonNullElse(redis.opsForList().size(key(sessionId, "events")), 0L);
    }

    @Override
    public List<InteractiveEvent> eventsFrom(String sessionId, long from) {
        List<String> raw =
                redis.opsForList().range(key(sessionId, "events"), Math.max(0, from), -1);
        if (raw == null) {
            return List.of();
        }
        return raw.stream()
                .map(json -> read(json, new TypeReference<InteractiveEvent>() {}))
                .toList();
    }

    @Override
    public void addInput(String sessionId, String value) {
        redis.opsForList().rightPush(key(sessionId, "inputs"), value == null ? "" : value);
        touch(sessionId);
    }

    @Override
    public long inputCount(String sessionId) {
        return Objects.requireNonNullElse(redis.opsForList().size(key(sessionId, "inputs")), 0L);
    }

    @Override
    public Optional<String> input(String sessionId, int index) {
        return Optional.ofNullable(redis.opsForList().index(key(sessionId, "inputs"), index));
    }

    @Override
    public boolean tryAcquireLease(String sessionId, String holder, Duration leaseTtl) {
        return Boolean.TRUE.equals(
                redis.opsForValue().setIfAbsent(key(sessionId, "lease"), holder, leaseTtl));
    }

    @Override
    public boolean renewLease(String sessionId, String holder, Duration leaseTtl) {
        String leaseKey = key(sessionId, "lease");
        if (!holder.equals(redis.opsForValue().get(leaseKey))) {
            return false;
        }
        return Boolean.TRUE.equals(redis.expire(leaseKey, leaseTtl));
    }

    @Override
    public void releaseLease(String sessionId, String holder) {
        String leaseKey = key(sessionId, "lease");
        if (holder.equals(redis.opsForValue().get(leaseKey))) {
            redis.delete(leaseKey);
        }
    }

    @Override
    public Set<String> runningSessionIds() {
        Set<String> ids = redis.opsForSet().members(RUNNING);
        return ids == null ? Set.of() : ids;
    }

    @Override
    public void forget(String sessionId) {
        redis.opsForSet().remove(RUNNING, sessionId);
    }

    private void touch(String sessionId) {
        for (String suffix : List.of("meta", "events", "inputs")) {
            redis.expire(key(sessionId, suffix), ttl);
        }
    }

    private static String key(String sessionId, String suffix) {
        return "interactive:" + sessionId + ":" + suffix;
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize interactive session data", e);
        }
    }

    private <T> T read(String json, TypeReference<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupted interactive session data", e);
        }
    }
}
