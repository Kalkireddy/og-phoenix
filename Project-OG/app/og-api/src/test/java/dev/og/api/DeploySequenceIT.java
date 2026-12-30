package dev.og.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import dev.og.OgApiApplication;
import dev.og.testsupport.MigrateJob;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * The deploy sequence against fresh infrastructure: the Argo CD sync hook runs
 * `og-api.jar migrate`, then the API starts with Flyway off and schema validation on.
 */
class DeploySequenceIT {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @BeforeAll
    static void start() {
        POSTGRES.start();
        REDIS.start();
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
        REDIS.stop();
    }

    @Test
    void apiRefusesAnEmptyDatabaseThenServesAfterMigrate() throws SQLException {
        // Before the hook: the API must not start, and must not create the schema itself.
        assertThatThrownBy(() -> startApi().close()).hasStackTraceContaining("missing table [orders]");
        assertThat(tableExists("flyway_schema_history")).isFalse();

        // The hook.
        MigrateJob.migrateOrFail(Path.of("."), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        long migrationsApplied = count("select count(*) from flyway_schema_history");

        // The rollout.
        try (ConfigurableApplicationContext api = startApi()) {
            TestRestTemplate http = new TestRestTemplate();
            String base = "http://localhost:" + api.getEnvironment().getProperty("local.server.port");

            ResponseEntity<JsonNode> ready = http.getForEntity(base + "/ready", JsonNode.class);
            assertThat(ready.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(ready.getBody().get("status").asText()).isEqualTo("UP");

            ResponseEntity<JsonNode> created =
                    http.postForEntity(base + "/orders", Map.of("item", "deploy", "qty", 1), JsonNode.class);
            assertThat(created.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
            String id = created.getBody().get("id").asText();
            assertThat(http.getForEntity(base + "/orders/" + id, JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        assertThat(count("select count(*) from flyway_schema_history")).isEqualTo(migrationsApplied);
    }

    /** Production settings, pinned so the test states the sequence it checks. */
    private static ConfigurableApplicationContext startApi() {
        return new SpringApplicationBuilder(OgApiApplication.class).run(
                "--server.port=0",
                "--spring.flyway.enabled=false",
                "--spring.jpa.hibernate.ddl-auto=validate",
                "--og.db.url=" + POSTGRES.getJdbcUrl(),
                "--OG_DB_USERNAME=" + POSTGRES.getUsername(),
                "--OG_DB_PASSWORD=" + POSTGRES.getPassword(),
                "--spring.data.redis.host=" + REDIS.getHost(),
                "--spring.data.redis.port=" + REDIS.getMappedPort(6379));
    }

    private static boolean tableExists(String table) throws SQLException {
        return count("select count(*) from information_schema.tables where table_schema = 'public' and table_name = '"
                + table + "'") > 0;
    }

    private static long count(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             ResultSet rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
