package dev.og.api.chaos;

import dev.og.api.ApiProperties;
import dev.og.common.stream.OrderStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.Limit;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Chaos state lives in Redis so every API replica sees the same levers. Reads happen on
 * every /orders request; they are two GETs on a local Redis.
 */
@Service
public class ChaosService {

    static final String LATENCY_KEY = "og:chaos:latency_ms";
    static final String ERRORS_KEY = "og:chaos:error_pct";
    static final String LEAK_KEY = "og:chaos:leak";
    private static final int BATCH = 1000;
    private static final Logger log = LoggerFactory.getLogger(ChaosService.class);

    private final StringRedisTemplate redis;
    private final OrderStream stream;
    private final ApiProperties props;

    ChaosService(StringRedisTemplate redis, OrderStream stream, ApiProperties props) {
        this.redis = redis;
        this.stream = stream;
        this.props = props;
    }

    public ChaosState current() {
        List<String> v = redis.opsForValue().multiGet(List.of(LATENCY_KEY, ERRORS_KEY, LEAK_KEY));
        if (v == null) {
            return ChaosState.NONE;
        }
        return new ChaosState(v.get(0) == null ? 0 : Long.parseLong(v.get(0)),
                v.get(1) == null ? 0 : Integer.parseInt(v.get(1)), v.get(2) != null);
    }

    public void setLatency(long ms) {
        require(ms >= 0 && ms <= 60_000, "ms must be between 0 and 60000");
        redis.opsForValue().set(LATENCY_KEY, Long.toString(ms));
        log.warn("chaos: latency set to {}ms", ms);
    }

    public void setErrors(int pct) {
        require(pct >= 0 && pct <= 100, "pct must be between 0 and 100");
        redis.opsForValue().set(ERRORS_KEY, Integer.toString(pct));
        log.warn("chaos: error rate set to {}%", pct);
    }

    public void startLeak() {
        redis.opsForValue().set(LEAK_KEY, "1");
        log.warn("chaos: memory leak started on every API replica");
    }

    /** Publishes n messages that reference no order. Workers spend payment latency on each. */
    public int flood(int n) {
        require(n >= 1 && n <= props.floodMax(), "n must be between 1 and " + props.floodMax());
        for (int sent = 0; sent < n; sent += BATCH) {
            int batch = Math.min(BATCH, n - sent);
            redis.executePipelined((RedisCallback<Object>) c -> {
                StringRedisConnection sc = (StringRedisConnection) c;
                for (int i = 0; i < batch; i++) {
                    sc.xAdd(StreamRecords.string(Map.of(OrderStream.FIELD_TYPE, OrderStream.TYPE_FLOOD))
                            .withStreamKey(stream.key()));
                }
                return null;
            });
        }
        log.warn("chaos: flooded stream {} with {} messages", stream.key(), n);
        return n;
    }

    /** Clears every lever and removes unprocessed flood messages. Real orders stay queued. */
    public long reset() {
        redis.delete(List.of(LATENCY_KEY, ERRORS_KEY, LEAK_KEY));
        long removed = 0;
        Range<String> window = Range.unbounded();
        while (true) {
            List<MapRecord<String, Object, Object>> page = redis.opsForStream()
                    .range(stream.key(), window, Limit.limit().count(BATCH));
            if (page == null || page.isEmpty()) {
                break;
            }
            List<RecordId> flood = new ArrayList<>();
            for (MapRecord<String, Object, Object> r : page) {
                if (OrderStream.TYPE_FLOOD.equals(r.getValue().get(OrderStream.FIELD_TYPE))) {
                    flood.add(r.getId());
                }
            }
            if (!flood.isEmpty()) {
                removed += redis.opsForStream().delete(stream.key(), flood.toArray(RecordId[]::new));
            }
            if (page.size() < BATCH) {
                break;
            }
            window = Range.rightUnbounded(Range.Bound.exclusive(page.get(page.size() - 1).getId().getValue()));
        }
        log.warn("chaos: reset, removed {} flood messages", removed);
        return removed;
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }
}
