package dev.og.worker;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

/** Bound from OG_WORKER_* environment variables, e.g. OG_WORKER_PAYMENT_LATENCY=500ms. */
@Validated
@ConfigurationProperties("og.worker")
public record WorkerProperties(
        @NotBlank String consumerName,
        boolean autoStart,
        Duration paymentLatency,
        @Min(0) @Max(100) int paymentFailurePct,
        @Min(1) int maxAttempts,
        Duration backoffInitial,
        Duration backoffMax,
        Duration claimMinIdle,
        Duration claimInterval,
        Duration pollTimeout,
        Duration shutdownTimeout) {

    /** backoffInitial * 2^(attempt-1), capped at backoffMax. */
    public Duration backoff(int attempt) {
        long ms = backoffInitial.toMillis() << Math.min(attempt - 1, 20);
        return Duration.ofMillis(Math.min(ms, backoffMax.toMillis()));
    }

    @Configuration
    @EnableConfigurationProperties(WorkerProperties.class)
    static class Config {
    }
}
