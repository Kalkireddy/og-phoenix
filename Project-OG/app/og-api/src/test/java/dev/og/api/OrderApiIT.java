package dev.og.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.Limit;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class OrderApiIT extends IntegrationTest {

    @Test
    void createPersistsPublishesAndReturns202() {
        long before = streamLength();

        ResponseEntity<JsonNode> created = http.postForEntity("/orders", Map.of("item", "widget", "qty", 2), JsonNode.class);

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String id = created.getBody().get("id").asText();
        assertThat(created.getBody().get("status").asText()).isEqualTo("PENDING");
        assertThat(created.getHeaders().getLocation()).hasToString("/orders/" + id);

        ResponseEntity<JsonNode> fetched = http.getForEntity("/orders/" + id, JsonNode.class);
        assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(fetched.getBody().get("item").asText()).isEqualTo("widget");
        assertThat(fetched.getBody().get("qty").asInt()).isEqualTo(2);

        assertThat(streamLength()).isEqualTo(before + 1);
        List<MapRecord<String, Object, Object>> last =
                redis.opsForStream().reverseRange(STREAM_KEY, Range.unbounded(), Limit.limit().count(1));
        assertThat(last.get(0).getValue())
                .containsEntry("type", "order")
                .containsEntry("orderId", id)
                .containsKey("traceparent");
    }

    @Test
    void rejectsInvalidOrders() {
        assertThat(http.postForEntity("/orders", Map.of("item", "widget", "qty", 0), String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/orders", Map.of("item", " ", "qty", 1), String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownOrderIs404() {
        assertThat(http.getForEntity("/orders/" + UUID.randomUUID(), String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsNewestFirstWithPagination() {
        for (int i = 0; i < 3; i++) {
            http.postForEntity("/orders", Map.of("item", "page-" + i, "qty", 1), JsonNode.class);
        }

        JsonNode page = http.getForObject("/orders?page=0&size=2", JsonNode.class);

        assertThat(page.get("items")).hasSize(2);
        assertThat(page.get("items").get(0).get("item").asText()).isEqualTo("page-2");
        assertThat(page.get("total").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(http.getForEntity("/orders?size=500", String.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void livenessIgnoresDependenciesAndReadinessChecksThem() {
        JsonNode live = http.getForObject("/healthz", JsonNode.class);
        assertThat(live.get("status").asText()).isEqualTo("UP");
        assertThat(live.get("components").fieldNames()).toIterable().containsExactly("livenessState");

        JsonNode ready = http.getForObject("/ready", JsonNode.class);
        assertThat(ready.get("status").asText()).isEqualTo("UP");
        assertThat(ready.get("components").fieldNames()).toIterable()
                .containsExactlyInAnyOrder("readinessState", "db", "redis");
    }

    @Test
    void metricsEndpointExposesCustomMetrics() {
        http.postForEntity("/orders", Map.of("item", "metrics", "qty", 1), JsonNode.class);

        String metrics = http.getForObject("/metrics", String.class);

        assertThat(metrics)
                .contains("og_orders_total{application=\"og-api\",status=\"created\"}")
                .contains("og_order_duration_seconds_bucket")
                .contains("og_queue_depth");
    }
}
