package dev.og.worker;

import static org.assertj.core.api.Assertions.fail;

import dev.og.common.order.OrderEntity;
import dev.og.common.order.OrderRepository;
import dev.og.common.stream.OrderStream;
import dev.og.testsupport.MigrateJob;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Real Postgres and Redis, shared by every test class in the JVM. The schema is owned by og-api
 * and created by its packaged {@code og-api.jar migrate}, as in production (see MigrateJob), so
 * og-api must be packaged first; the reactor builds it before this module. Each subclass sets its own
 * og.stream.key, because Spring caches contexts and their consumers keep running between classes.
 *
 * <p>Every worker setting the tests assume is pinned here. Subclasses override with their own
 * {@code @TestPropertySource}, which takes precedence over this one (not {@code @SpringBootTest
 * properties}, whose precedence against inherited pins is not what you would guess).
 * HermeticTestEnvironment (og-common test-jar) strips OG_* / SPRING_* / MANAGEMENT_* / SERVER_* /
 * LOGGING_* variables, so results do not depend on the shell or the CI agent.
 */
@TestPropertySource(properties = {
        "og.db.username-secret=OG_DB_USERNAME",
        "og.db.password-secret=OG_DB_PASSWORD",
        "og.secrets.ttl=5m",
        "og.stream.group=og-workers",
        "og.worker.consumer-name=test-worker",
        "og.worker.auto-start=true",
        "og.worker.payment-latency=50ms",
        "og.worker.payment-failure-pct=0",
        "og.worker.max-attempts=4",
        "og.worker.backoff-initial=500ms",
        "og.worker.backoff-max=10s",
        "og.worker.claim-min-idle=60s",
        "og.worker.claim-interval=30s",
        "og.worker.poll-timeout=500ms",
        "og.worker.shutdown-timeout=25s",
        "spring.data.redis.password=",
        // Production values: the schema comes from og-api's `migrate` (static block).
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureObservability
abstract class WorkerIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
        MigrateJob.migrateOrFail(Path.of("../og-api"), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
    }

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry r) {
        // Container coordinates only; everything static is pinned above. Canonical names, never
        // the OG_* aliases: see HermeticTestEnvironment.
        r.add("og.db.url", POSTGRES::getJdbcUrl);
        r.add("OG_DB_USERNAME", POSTGRES::getUsername); // secret values, looked up by name
        r.add("OG_DB_PASSWORD", POSTGRES::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    OrderRepository orders;

    @Autowired
    OrderStream stream;

    @Autowired
    StringRedisTemplate redis;

    /** Does what og-api does for POST /orders. */
    UUID placeOrder(String item) {
        OrderEntity order = orders.save(new OrderEntity(item, 1));
        stream.publishOrder(order.getId());
        return order.getId();
    }

    OrderEntity order(UUID id) {
        return orders.findById(id).orElseThrow();
    }

    long pendingCount() {
        return redis.opsForStream().pending(stream.key(), stream.group()).getTotalPendingMessages();
    }

    static void await(Duration timeout, BooleanSupplier condition) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                fail("condition not met within " + timeout);
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                fail("interrupted");
            }
        }
    }
}
