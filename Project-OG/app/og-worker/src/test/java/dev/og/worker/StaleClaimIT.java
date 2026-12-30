package dev.og.worker;

import static org.assertj.core.api.Assertions.assertThat;

import dev.og.common.order.OrderStatus;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;

@SpringBootTest
@TestPropertySource(properties = {
        "og.stream.key=test:stale",
        "og.worker.auto-start=false",
        "og.worker.consumer-name=survivor",
        "og.worker.claim-min-idle=300ms"})
class StaleClaimIT extends WorkerIntegrationTest {

    @Autowired
    StreamConsumer consumer;

    @Test
    @SuppressWarnings("unchecked")
    void entriesLeftPendingByDeadConsumerAreClaimedOnStartup() throws InterruptedException {
        stream.ensureGroup();
        UUID id = placeOrder("orphaned");

        // A consumer reads the message and dies before acknowledging it (e.g. Spot reclaim).
        List<MapRecord<String, Object, Object>> read = redis.opsForStream().read(
                Consumer.from(stream.group(), "dead-pod"), StreamReadOptions.empty().count(1),
                StreamOffset.create(stream.key(), ReadOffset.lastConsumed()));
        assertThat(read).hasSize(1);
        assertThat(pendingCount()).isEqualTo(1);
        Thread.sleep(400); // longer than claim-min-idle

        consumer.start();
        try {
            await(Duration.ofSeconds(10), () -> order(id).getStatus() == OrderStatus.PAID);
            await(Duration.ofSeconds(5), () -> pendingCount() == 0);
        } finally {
            consumer.stop();
        }
    }
}
