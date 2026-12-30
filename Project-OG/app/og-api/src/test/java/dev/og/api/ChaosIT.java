package dev.og.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import dev.og.api.chaos.LeakWatcher;
import dev.og.common.order.OrderRepository;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ChaosIT extends IntegrationTest {

    @Autowired
    OrderRepository orders;

    @Autowired
    LeakWatcher leak;

    @AfterEach
    void reset() {
        http.delete("/chaos");
    }

    @Test
    void latencySlowsOrderRequestsOnly() {
        JsonNode state = http.postForObject("/chaos/latency?ms=400", null, JsonNode.class);
        assertThat(state.get("latencyMs").asLong()).isEqualTo(400);

        long start = System.nanoTime();
        assertThat(http.getForEntity("/orders", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((System.nanoTime() - start) / 1_000_000).isGreaterThanOrEqualTo(400);

        start = System.nanoTime();
        http.getForEntity("/healthz", String.class);
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(400);
    }

    @Test
    void errorsFailOrderRequests() {
        http.postForObject("/chaos/errors?pct=100", null, JsonNode.class);
        for (int i = 0; i < 5; i++) {
            assertThat(http.getForEntity("/orders", String.class).getStatusCode())
                    .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        }
        assertThat(http.getForEntity("/chaos", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        String metrics = http.getForObject("/metrics", String.class);
        assertThat(metrics).containsPattern("og_order_duration_seconds_count\\{.*outcome=\"error\"");
    }

    @Test
    void rejectsOutOfRangeLevers() {
        assertThat(http.postForEntity("/chaos/errors?pct=101", null, String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/chaos/latency?ms=-1", null, String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/chaos/flood?n=0", null, String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void floodPublishesWithoutCreatingOrdersAndResetRemovesIt() {
        long streamBefore = streamLength();
        long ordersBefore = orders.count();

        ResponseEntity<JsonNode> res = http.postForEntity("/chaos/flood?n=2500", null, JsonNode.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(res.getBody().get("published").asInt()).isEqualTo(2500);
        assertThat(streamLength()).isEqualTo(streamBefore + 2500);
        assertThat(orders.count()).isEqualTo(ordersBefore);

        JsonNode reset = http.exchange("/chaos", HttpMethod.DELETE, null, JsonNode.class).getBody();
        assertThat(reset.get("floodMessagesRemoved").asLong()).isEqualTo(2500);
        assertThat(streamLength()).isEqualTo(streamBefore);
    }

    @Test
    void leakRetainsMemoryUntilReset() throws InterruptedException {
        ResponseEntity<JsonNode> res = http.postForEntity("/chaos/leak", null, JsonNode.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(res.getBody().get("leaking").asBoolean()).isTrue();

        leak.tick();
        leak.tick();
        assertThat(leak.retainedChunks()).isGreaterThanOrEqualTo(2);

        http.delete("/chaos");
        // A scheduled tick that read the flag just before the reset can add one more chunk;
        // the next tick sees the flag gone and releases it.
        long deadline = System.currentTimeMillis() + 3000;
        while (leak.retainedChunks() > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertThat(leak.retainedChunks()).isZero();
    }

    @Test
    void resetClearsEveryLever() {
        http.postForObject("/chaos/latency?ms=100", null, JsonNode.class);
        http.postForObject("/chaos/errors?pct=50", null, JsonNode.class);
        http.postForObject("/chaos/leak", null, JsonNode.class);

        JsonNode reset = http.exchange("/chaos", HttpMethod.DELETE, null, JsonNode.class).getBody();

        assertThat(reset.get("state")).isEqualTo(http.getForObject("/chaos", JsonNode.class));
        assertThat(http.getForObject("/chaos", Map.class))
                .containsEntry("latencyMs", 0).containsEntry("errorPct", 0).containsEntry("leaking", false);
    }
}
