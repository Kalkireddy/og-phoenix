package dev.og.api.migrate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Exercises the real CLI path against a database nothing else has touched. The other API tests
 * get their schema from in-context Flyway, a path production never uses, so they cannot catch a
 * broken `migrate` entrypoint.
 */
class MigrateCommandIT {

    static final PostgreSQLContainer<?> EMPTY = new PostgreSQLContainer<>("postgres:16-alpine");

    @BeforeAll
    static void start() {
        EMPTY.start();
    }

    @AfterAll
    static void stop() {
        EMPTY.stop();
    }

    /**
     * DB settings only: migrate must not need Redis or anything else. Canonical property names and
     * every setting migrate reads are pinned; HermeticTestEnvironment strips exported OG_* etc.
     */
    private static String[] args(String jdbcUrl) {
        return new String[] {
                "--og.db.url=" + jdbcUrl,
                "--og.db.username-secret=OG_DB_USERNAME",
                "--og.db.password-secret=OG_DB_PASSWORD",
                "--og.secrets.ttl=5m",
                "--OG_DB_USERNAME=" + EMPTY.getUsername(),
                "--OG_DB_PASSWORD=" + EMPTY.getPassword()};
    }

    @Test
    void migratesEmptyDatabaseAndIsANoOpWhenCurrent() throws SQLException {
        assertThat(tableExists("orders")).isFalse();
        assertThat(tableExists("flyway_schema_history")).isFalse();

        assertThat(MigrateCommand.run(args(EMPTY.getJdbcUrl()))).isZero();

        assertThat(tableExists("orders")).isTrue();
        assertThat(tableExists("flyway_schema_history")).isTrue();
        long applied = count("select count(*) from flyway_schema_history where success");
        assertThat(applied).isPositive();

        assertThat(MigrateCommand.run(args(EMPTY.getJdbcUrl()))).isZero();
        assertThat(count("select count(*) from flyway_schema_history")).isEqualTo(applied);
    }

    @Test
    void unreachableDatabaseExitsOneWithReasonOnStderr() {
        PrintStream original = System.err;
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        System.setErr(new PrintStream(stderr, true, StandardCharsets.UTF_8));
        try {
            assertThat(MigrateCommand.run(args("jdbc:postgresql://127.0.0.1:1/nothing"))).isEqualTo(1);
        } finally {
            System.setErr(original);
        }
        assertThat(stderr.toString(StandardCharsets.UTF_8))
                .startsWith("og-api migrate failed: ")
                .contains("127.0.0.1:1");
    }

    private static boolean tableExists(String table) throws SQLException {
        return count("select count(*) from information_schema.tables where table_schema = 'public' and table_name = '"
                + table + "'") > 0;
    }

    private static long count(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(EMPTY.getJdbcUrl(), EMPTY.getUsername(), EMPTY.getPassword());
             ResultSet rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
