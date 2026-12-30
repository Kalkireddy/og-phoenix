package dev.og.common.secrets;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CachingSecretProviderTest {

    private final AtomicInteger version = new AtomicInteger(1);
    private final AtomicInteger reads = new AtomicInteger();
    private final SecretProvider backend = name -> {
        reads.incrementAndGet();
        return "secret-v" + version.get();
    };

    @Test
    void servesCachedValueUntilTtlExpires() {
        MutableClock clock = new MutableClock();
        CachingSecretProvider provider = new CachingSecretProvider(backend, Duration.ofMinutes(5), clock);

        assertThat(provider.get("db")).isEqualTo("secret-v1");
        version.set(2);
        clock.advance(Duration.ofMinutes(4));
        assertThat(provider.get("db")).isEqualTo("secret-v1");
        clock.advance(Duration.ofMinutes(2));
        assertThat(provider.get("db")).isEqualTo("secret-v2");
        assertThat(reads).hasValue(2);
    }

    @Test
    void invalidateForcesReread() {
        CachingSecretProvider provider = new CachingSecretProvider(backend, Duration.ofMinutes(5), new MutableClock());
        provider.get("db");
        version.set(2);
        provider.invalidate("db");
        assertThat(provider.get("db")).isEqualTo("secret-v2");
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
