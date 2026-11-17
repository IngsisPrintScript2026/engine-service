package com.ingsis.snippetManager.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

/**
 * A StringRedisTemplate backed by in-memory maps: enough of Redis (hashes, lists, sets, sorted
 * sets, strings) for the stores to be tested end to end without a server.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public final class FakeRedis {

    public final Map<String, Map<Object, Object>> hashes = new HashMap<>();
    public final Map<String, List<String>> lists = new HashMap<>();
    public final Map<String, Set<String>> sets = new HashMap<>();
    public final Map<String, TreeMap<String, Double>> zsets = new HashMap<>();
    public final Map<String, String> values = new HashMap<>();
    public final StringRedisTemplate template = mock(StringRedisTemplate.class);
    public final StreamOperations<String, Object, Object> streams = mock(StreamOperations.class);

    public FakeRedis() {
        hashes();
        lists();
        sets();
        zsets();
        values();
        when(template.opsForStream()).thenReturn((StreamOperations) streams);
        when(template.expire(anyString(), any())).thenReturn(true);
        when(template.delete(anyString()))
                .thenAnswer(i -> values.remove((String) i.getArgument(0)) != null);
        when(template.keys(anyString()))
                .thenAnswer(
                        i -> {
                            String prefix = ((String) i.getArgument(0)).replace("*", "");
                            Set<String> keys = new HashSet<>();
                            values.keySet().stream()
                                    .filter(k -> k.startsWith(prefix))
                                    .forEach(keys::add);
                            return keys;
                        });
    }

    private Map<Object, Object> hash(Object key) {
        return hashes.computeIfAbsent((String) key, k -> new LinkedHashMap<>());
    }

    private void hashes() {
        HashOperations<String, Object, Object> ops = mock(HashOperations.class);
        when(template.opsForHash()).thenReturn((HashOperations) ops);
        when(ops.entries(anyString())).thenAnswer(i -> new HashMap<>(hash(i.getArgument(0))));
        org.mockito.Mockito.doAnswer(
                        i -> {
                            hash(i.getArgument(0)).putAll(i.getArgument(1));
                            return null;
                        })
                .when(ops)
                .putAll(anyString(), anyMap());
        org.mockito.Mockito.doAnswer(
                        i -> hash(i.getArgument(0)).put(i.getArgument(1), i.getArgument(2)))
                .when(ops)
                .put(anyString(), any(), any());
        when(ops.putIfAbsent(anyString(), any(), any()))
                .thenAnswer(
                        i ->
                                hash(i.getArgument(0))
                                                .putIfAbsent(i.getArgument(1), i.getArgument(2))
                                        == null);
        when(ops.increment(anyString(), any(), anyLong()))
                .thenAnswer(
                        i -> {
                            Map<Object, Object> h = hash(i.getArgument(0));
                            long next =
                                    Long.parseLong(
                                                    String.valueOf(
                                                            h.getOrDefault(i.getArgument(1), "0")))
                                            + (long) i.getArgument(2);
                            h.put(i.getArgument(1), String.valueOf(next));
                            return next;
                        });
    }

    private List<String> list(Object key) {
        return lists.computeIfAbsent((String) key, k -> new ArrayList<>());
    }

    private void lists() {
        ListOperations<String, String> ops = mock(ListOperations.class);
        when(template.opsForList()).thenReturn(ops);
        when(ops.size(anyString())).thenAnswer(i -> (long) list(i.getArgument(0)).size());
        when(ops.rightPush(anyString(), anyString()))
                .thenAnswer(
                        i -> {
                            list(i.getArgument(0)).add(i.getArgument(1));
                            return (long) list(i.getArgument(0)).size();
                        });
        when(ops.range(anyString(), anyLong(), anyLong()))
                .thenAnswer(
                        i -> {
                            List<String> l = list(i.getArgument(0));
                            int from = (int) Math.min((long) i.getArgument(1), l.size());
                            return new ArrayList<>(l.subList(from, l.size()));
                        });
        when(ops.index(anyString(), anyLong()))
                .thenAnswer(
                        i -> {
                            List<String> l = list(i.getArgument(0));
                            long idx = i.getArgument(1);
                            return idx < l.size() ? l.get((int) idx) : null;
                        });
    }

    private Set<String> set(Object key) {
        return sets.computeIfAbsent((String) key, k -> new HashSet<>());
    }

    private void sets() {
        SetOperations<String, String> ops = mock(SetOperations.class);
        when(template.opsForSet()).thenReturn(ops);
        when(ops.add(anyString(), any(String[].class)))
                .thenAnswer(i -> set(i.getArgument(0)).add(i.getArgument(1)) ? 1L : 0L);
        when(ops.remove(anyString(), any()))
                .thenAnswer(i -> set(i.getArgument(0)).remove(i.getArgument(1)) ? 1L : 0L);
        when(ops.members(anyString())).thenAnswer(i -> new HashSet<>(set(i.getArgument(0))));
    }

    private TreeMap<String, Double> zset(Object key) {
        return zsets.computeIfAbsent((String) key, k -> new TreeMap<>());
    }

    private void zsets() {
        ZSetOperations<String, String> ops = mock(ZSetOperations.class);
        when(template.opsForZSet()).thenReturn(ops);
        when(ops.add(anyString(), anyString(), anyDouble()))
                .thenAnswer(
                        i ->
                                zset(i.getArgument(0)).put(i.getArgument(1), i.getArgument(2))
                                        == null);
        when(ops.remove(anyString(), any()))
                .thenAnswer(i -> zset(i.getArgument(0)).remove(i.getArgument(1)) != null ? 1L : 0L);
        when(ops.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenAnswer(
                        i -> {
                            double min = i.getArgument(1);
                            double max = i.getArgument(2);
                            Set<String> ids = new java.util.LinkedHashSet<>();
                            zset(i.getArgument(0))
                                    .forEach(
                                            (id, score) -> {
                                                if (score >= min && score <= max) {
                                                    ids.add(id);
                                                }
                                            });
                            return ids;
                        });
    }

    private void values() {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(ops);
        org.mockito.Mockito.doAnswer(i -> values.put(i.getArgument(0), i.getArgument(1)))
                .when(ops)
                .set(anyString(), anyString());
        when(ops.get(anyString())).thenAnswer(i -> values.get((String) i.getArgument(0)));
        when(ops.setIfAbsent(anyString(), anyString(), any(java.time.Duration.class)))
                .thenAnswer(i -> values.putIfAbsent(i.getArgument(0), i.getArgument(1)) == null);
    }
}
