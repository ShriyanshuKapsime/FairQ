package com.fairqueue.api.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Bounded TTL cache for {@code Idempotency-Key} headers on {@code POST /api/v1/allocations/next}
 * to protect against accidental duplicate allocation submissions.
 */
@Component
public final class IdempotencyCache {

    private static final long TTL_MILLIS = 15_000L;
    private static final int MAX_ENTRIES = 128;

    private record CacheEntry<T>(T value, long createdAtMillis) {
    }

    private final Map<String, CacheEntry<Object>> entries = new LinkedHashMap<String, CacheEntry<Object>>(MAX_ENTRIES, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry<Object>> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    @SuppressWarnings("unchecked")
    public synchronized <T> Optional<T> getIfFresh(String key, Class<T> type) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        CacheEntry<Object> entry = entries.get(key.trim());
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now().toEpochMilli() - entry.createdAtMillis() > TTL_MILLIS) {
            entries.remove(key.trim());
            return Optional.empty();
        }
        if (type.isInstance(entry.value())) {
            return Optional.of((T) entry.value());
        }
        return Optional.empty();
    }

    public synchronized void put(String key, Object value) {
        if (key == null || key.isBlank() || value == null) {
            return;
        }
        entries.put(key.trim(), new CacheEntry<>(value, Instant.now().toEpochMilli()));
    }
}
