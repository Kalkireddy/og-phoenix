package dev.og.api;

import dev.og.common.OgMetrics;
import dev.og.common.stream.OrderStream;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(ApiProperties.class)
public class ApiConfig implements WebMvcConfigurer {

    private final ApiProperties props;

    ApiConfig(ApiProperties props, MeterRegistry registry, OrderStream stream) {
        this.props = props;
        // Read on scrape. KEDA reads the stream directly; this is for dashboards and alerts.
        Gauge.builder(OgMetrics.QUEUE_DEPTH, stream, OrderStream::depth)
                .description("Messages in the orders stream not yet processed")
                .register(registry);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (props.corsAllowedOrigins() != null && !props.corsAllowedOrigins().isEmpty()) {
            registry.addMapping("/**")
                    .allowedOrigins(props.corsAllowedOrigins().toArray(String[]::new))
                    .allowedMethods("GET", "POST", "DELETE");
        }
    }
}
