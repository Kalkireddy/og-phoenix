package dev.og.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * Starts a real SpringApplication with a simulated developer shell, proving the post-processor
 * is registered, runs before Spring Boot's own environment handling, and blocks relaxed binding.
 */
class HermeticTestEnvironmentTest {

    static class EmptyConfig {
    }

    @Test
    void exportedAppVariablesNeverReachTheContext() {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of(
                        "OG_DB_URL", "jdbc:postgresql://localhost:5432/dev",
                        "OG_WORKER_MAX_ATTEMPTS", "99",
                        "SPRING_DATA_REDIS_HOST", "shell-redis",
                        "MANAGEMENT_ENDPOINTS_WEB_BASE_PATH", "/shell",
                        "SPRING_APPLICATION_JSON", "{\"og\":{\"stream\":{\"key\":\"shell\"}}}",
                        "PATH", "/usr/bin",
                        "DOCKER_HOST", "unix:///var/run/docker.sock")));

        SpringApplication app = new SpringApplication(EmptyConfig.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setEnvironment(env);
        try (ConfigurableApplicationContext ctx = app.run()) {
            Binder binder = Binder.get(ctx.getEnvironment());
            assertThat(binder.bind("og.db.url", Bindable.of(String.class)).isBound()).isFalse();
            assertThat(binder.bind("og.worker.max-attempts", Bindable.of(Integer.class)).isBound()).isFalse();
            assertThat(binder.bind("spring.data.redis.host", Bindable.of(String.class)).isBound()).isFalse();
            assertThat(binder.bind("management.endpoints.web.base-path", Bindable.of(String.class)).isBound()).isFalse();
            assertThat(binder.bind("og.stream.key", Bindable.of(String.class)).isBound()).isFalse();
            // Non-application variables survive: Testcontainers and the JVM still need them.
            assertThat(ctx.getEnvironment().getProperty("PATH")).isEqualTo("/usr/bin");
            assertThat(ctx.getEnvironment().getProperty("DOCKER_HOST")).isEqualTo("unix:///var/run/docker.sock");
        }
    }

    @Test
    void classifiesKeys() {
        assertThat(HermeticTestEnvironment.configuresApp("OG_DB_URL")).isTrue();
        assertThat(HermeticTestEnvironment.configuresApp("og.db.url")).isTrue();
        assertThat(HermeticTestEnvironment.configuresApp("SERVER_PORT")).isTrue();
        assertThat(HermeticTestEnvironment.configuresApp("LOGGING_LEVEL_ROOT")).isTrue();
        assertThat(HermeticTestEnvironment.configuresApp("OGRE")).isFalse();
        assertThat(HermeticTestEnvironment.configuresApp("HOME")).isFalse();
        assertThat(HermeticTestEnvironment.configuresApp("TESTCONTAINERS_RYUK_DISABLED")).isFalse();
    }
}
