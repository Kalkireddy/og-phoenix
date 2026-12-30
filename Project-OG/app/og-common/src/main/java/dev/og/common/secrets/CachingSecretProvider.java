package dev.og.common.secrets;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TTL cache in front of a slower backend. With a 5-minute TTL a rotated secret is picked up
 * within 5 minutes, or immediately after {@link #invalidate} on an auth failure.
 */
public class CachingSecretProvider implements SecretProvider {

    private record Entry(String value, Instant expiresAt) {
    }

    private final SecretProvider delegate;
    private final Duration ttl;
    private final Clock clock;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    public CachingSecretProvider(SecretProvider delegate, Duration ttl, Clock clock) {
        this.delegate = delegate;
        this.ttl = ttl;
        this.clock = clock;
    }

    @Override
    public String get(String name) {
        Instant now = clock.instant();
        return cache.compute(name, (k, e) ->
                e != null && now.isBefore(e.expiresAt()) ? e : new Entry(delegate.get(k), now.plus(ttl))).value();
    }

    @Override
    public void invalidate(String name) {
        cache.remove(name);
        delegate.invalidate(name);
    }
}
