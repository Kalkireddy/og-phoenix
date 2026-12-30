package dev.og.api;

import dev.og.testsupport.MigrateJob;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Real Postgres and Redis, shared by every test class in the JVM. The schema is created by the
 * packaged {@code og-api.jar migrate}, the same path production uses (see MigrateJob).
 *
 * <p>Every application setting these tests assume is pinned here, and HermeticTestEnvironment
 * (og-common test-jar) strips OG_* / SPRING_* / MANAGEMENT_* / SERVER_* / LOGGING_* variables, so
 * results are the same on a laptop with a configured shell and on a bare CI agent.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "og.db.username-secret=OG_DB_USERNAME",
        "og.db.password-secret=OG_DB_PASSWORD",
        "og.secrets.ttl=5m",
        "og.stream.key=" + IntegrationTest.STREAM_KEY,
        "og.stream.group=og-workers",
        "og.api.chaos-enabled=true",
        "og.api.leak-chunk=1MB",
        "og.api.flood-max=100000",
        "spring.data.redis.password=",
        // Production values: the schema comes from `migrate` (static block), never from startup.
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "management.endpoints.web.base-path=/",
        "management.endpoints.web.exposure.include=health,info,prometheus",
        "management.endpoints.web.path-mapping.prometheus=metrics",
        "management.endpoint.health.show-components=always"})
@AutoConfigureObservability
abstract class IntegrationTest {

    static final String STREAM_KEY = "og:orders";

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
        MigrateJob.migrateOrFail(Path.of("."), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry r) {
        // Canonical property names, never the OG_* aliases: see HermeticTestEnvironment.
        r.add("og.db.url", POSTGRES::getJdbcUrl);
        r.add("OG_DB_USERNAME", POSTGRES::getUsername); // secret values, looked up by name
        r.add("OG_DB_PASSWORD", POSTGRES::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    TestRestTemplate http;

    @Autowired
    StringRedisTemplate redis;

    long streamLength() {
        Long size = redis.opsForStream().size(STREAM_KEY);
        return size == null ? 0 : size;
    }
}
