package dev.og.api.migrate;

import dev.og.common.config.CommonConfig;
import dev.og.common.config.DbProperties;
import dev.og.common.config.SecretBackedDataSource;
import dev.og.common.secrets.SecretProperties;
import dev.og.common.secrets.SecretProvider;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.output.MigrateOutput;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.Environment;

/**
 * {@code java -jar og-api.jar migrate}: applies Flyway migrations, exits 0 on success (including
 * when the schema is already current) and 1 on failure, with the reason on stderr.
 *
 * <p>The context is deliberately minimal: no auto-configuration and no component scan, so JPA,
 * Hibernate schema validation, Redis and the web server are never initialised. It holds only
 * config binding, the SecretProvider, and an unpooled DataSource. It needs the OG_DB_* variables
 * and nothing else.
 */
public final class MigrateCommand {

    static final String LOCATION = "classpath:db/migration";
    private static final Logger log = LoggerFactory.getLogger(MigrateCommand.class);

    private MigrateCommand() {
    }

    public static int run(String... args) {
        SpringApplication app = new SpringApplication(Context.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        try (ConfigurableApplicationContext ctx = app.run(args)) {
            migrate(ctx.getBean(DataSource.class));
            return 0;
        } catch (RuntimeException e) {
            log.error("migrate failed", e);
            System.err.println("og-api migrate failed: " + reason(e));
            return 1;
        }
    }

    /** The driver's SQLException says which host and database; the socket error beneath it does not. */
    static String reason(Throwable e) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException) {
                cause = t;
            }
        }
        return cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }

    static void migrate(DataSource dataSource) {
        Flyway flyway = Flyway.configure().dataSource(dataSource).locations(LOCATION).load();
        MigrateResult result = flyway.migrate();
        for (MigrateOutput m : result.migrations) {
            log.info("applied migration version={} description=\"{}\" time={}ms", m.version, m.description, m.executionTime);
        }
        MigrationInfo current = flyway.info().current();
        String version = current == null ? "none" : current.getVersion().getVersion();
        if (result.migrationsExecuted == 0) {
            log.info("schema already current at version {}, nothing to apply", version);
        } else {
            log.info("applied {} migration(s), schema now at version {}", result.migrationsExecuted, version);
        }
    }

    /** Not a @Configuration, so the API's component scan never picks it up. */
    @EnableConfigurationProperties({DbProperties.class, SecretProperties.class})
    static class Context {

        @Bean
        SecretProvider secretProvider(Environment env, SecretProperties props) {
            return CommonConfig.defaultSecretProvider(env, props);
        }

        @Bean
        DataSource dataSource(DbProperties db, SecretProvider secrets) {
            return new SecretBackedDataSource(db, secrets);
        }
    }
}
