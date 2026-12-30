package dev.og.testsupport;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * Test-only: removes every environment variable that can configure the application (OG_*, and
 * the SPRING_ / MANAGEMENT_ / SERVER_ / LOGGING_ families Spring relaxed-binds) from each Spring
 * context started in a test JVM, including MigrateCommand's. Test results must not depend on
 * what the developer's shell or the CI agent happens to export.
 *
 * <p>Registered via META-INF/spring.factories in this module's test-jar, which og-api and
 * og-worker put on their test classpath. Runs before Spring Boot reads the environment for
 * SPRING_APPLICATION_JSON, profiles or config imports.
 */
public class HermeticTestEnvironment implements EnvironmentPostProcessor, Ordered {

    static final List<String> APP_PREFIXES = List.of("OG", "SPRING", "MANAGEMENT", "SERVER", "LOGGING");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        String name = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
        PropertySource<?> source = env.getPropertySources().get(name);
        if (!(source instanceof MapPropertySource map)) {
            return;
        }
        Map<String, Object> kept = new HashMap<>();
        map.getSource().forEach((key, value) -> {
            if (!configuresApp(key)) {
                kept.put(key, value);
            }
        });
        env.getPropertySources().replace(name, new SystemEnvironmentPropertySource(name, kept));
    }

    public static boolean configuresApp(String key) {
        String k = key.toUpperCase(Locale.ROOT);
        return APP_PREFIXES.stream().anyMatch(p -> k.startsWith(p + "_") || k.startsWith(p + "."));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
