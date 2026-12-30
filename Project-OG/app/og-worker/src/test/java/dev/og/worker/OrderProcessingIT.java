package dev.og.worker;

import static org.assertj.core.api.Assertions.assertThat;

import dev.og.common.OgMetrics;
import dev.og.common.order.OrderStatus;
import dev.og.common.stream.OrderStream;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.redis.connection.stream.StreamRecords;

@SpringBootTest
@TestPropertySource(properties = "og.stream.key=test:processing")
class OrderProcessingIT extends WorkerIntegrationTest {

    @Autowired
    MeterRegistry registry;

    @Test
    void pendingOrderIsPaidAndMessageAcknowledged() {
        UUID id = placeOrder("widget");

        await(Duration.ofSeconds(10), () -> order(id).getStatus() == OrderStatus.PAID);

        assertThat(order(id).getAttempts()).isEqualTo(1);
        await(Duration.ofSeconds(5), () -> redis.opsForStream().size(stream.key()) == 0 && pendingCount() == 0);
        assertThat(registry.get(OgMetrics.ORDERS).tag("status", "paid").counter().count()).isGreaterThanOrEqualTo(1);
        assertThat(registry.get(OgMetrics.WORKER_TASK_DURATION).tag("outcome", "paid").timer().count())
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void redeliveredMessageForPaidOrderIsSkipped() {
        UUID id = placeOrder("once");
        await(Duration.ofSeconds(10), () -> order(id).getStatus() == OrderStatus.PAID);

        stream.publishOrder(id); // at-least-once: the same order can arrive twice

        await(Duration.ofSeconds(10), () -> registry.find(OgMetrics.WORKER_TASK_DURATION)
                .tag("outcome", "duplicate").timer() != null);
        assertThat(order(id).getAttempts()).isEqualTo(1);
    }

    @Test
    void floodMessagesAreConsumedWithoutOrders() {
        long ordersBefore = orders.count();
        for (int i = 0; i < 5; i++) {
            redis.opsForStream().add(StreamRecords.string(Map.of(OrderStream.FIELD_TYPE, OrderStream.TYPE_FLOOD))
                    .withStreamKey(stream.key()));
        }

        await(Duration.ofSeconds(10), () -> redis.opsForStream().size(stream.key()) == 0);

        assertThat(orders.count()).isEqualTo(ordersBefore);
        assertThat(registry.get(OgMetrics.WORKER_TASK_DURATION).tag("type", "flood").timer().count())
                .isGreaterThanOrEqualTo(5);
    }
}
