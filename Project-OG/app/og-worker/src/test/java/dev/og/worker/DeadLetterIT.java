package dev.og.worker;

import static org.assertj.core.api.Assertions.assertThat;

import dev.og.common.OgMetrics;
import dev.og.common.order.OrderEntity;
import dev.og.common.order.OrderStatus;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "og.stream.key=test:dead-letter",
        "og.worker.payment-failure-pct=100",
        "og.worker.max-attempts=3",
        "og.worker.backoff-initial=100ms",
        "og.worker.backoff-max=1s"})
class DeadLetterIT extends WorkerIntegrationTest {

    @Autowired
    MeterRegistry registry;

    @Autowired
    WorkerProperties props;

    @Test
    void backoffIsExponentialAndCapped() {
        assertThat(props.backoff(1)).isEqualTo(Duration.ofMillis(100));
        assertThat(props.backoff(2)).isEqualTo(Duration.ofMillis(200));
        assertThat(props.backoff(3)).isEqualTo(Duration.ofMillis(400));
        assertThat(props.backoff(10)).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void failingPaymentIsRetriedThenDeadLettered() {
        long start = System.nanoTime();
        UUID id = placeOrder("doomed");

        await(Duration.ofSeconds(15), () -> order(id).getStatus() == OrderStatus.DEAD_LETTER);

        OrderEntity order = order(id);
        assertThat(order.getAttempts()).isEqualTo(3);
        assertThat(order.getLastError()).contains("declined");
        // two backoffs between three attempts: 100ms + 200ms
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(300));
        await(Duration.ofSeconds(5), () -> redis.opsForStream().size(stream.key()) == 0 && pendingCount() == 0);
        assertThat(registry.get(OgMetrics.ORDERS).tag("status", "dead_letter").counter().count())
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void orderOverItsRetryBudgetIsDeadLetteredWithoutCharging() {
        OrderEntity order = new OrderEntity("exhausted", 1);
        for (int i = 0; i < 3; i++) {
            order.recordAttempt();
        }
        orders.save(order);
        stream.publishOrder(order.getId());

        await(Duration.ofSeconds(10), () -> order(order.getId()).getStatus() == OrderStatus.DEAD_LETTER);
        assertThat(order(order.getId()).getAttempts()).isEqualTo(3);
    }
}
