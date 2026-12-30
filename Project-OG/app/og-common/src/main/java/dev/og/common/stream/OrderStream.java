package dev.og.common.stream;

import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * The orders Redis stream. Messages carry the order id plus W3C trace headers, so the
 * worker's span joins the API request's trace.
 */
@Component
public class OrderStream {

    public static final String FIELD_TYPE = "type";
    public static final String FIELD_ORDER_ID = "orderId";
    public static final String TYPE_ORDER = "order";
    public static final String TYPE_FLOOD = "flood";

    private static final Logger log = LoggerFactory.getLogger(OrderStream.class);

    private final StringRedisTemplate redis;
    private final StreamProperties props;
    private final Tracer tracer;
    private final Propagator propagator;

    public OrderStream(StringRedisTemplate redis, StreamProperties props, Tracer tracer, Propagator propagator) {
        this.redis = redis;
        this.props = props;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    public String key() {
        return props.key();
    }

    public String group() {
        return props.group();
    }

    public RecordId publishOrder(UUID orderId) {
        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_TYPE, TYPE_ORDER);
        fields.put(FIELD_ORDER_ID, orderId.toString());
        TraceContext ctx = tracer.currentTraceContext().context();
        if (ctx != null) {
            propagator.inject(ctx, fields, Map::put);
        }
        return redis.opsForStream().add(StreamRecords.string(fields).withStreamKey(props.key()));
    }

    /** Length of the stream. Workers XDEL after XACK, so this is backlog plus in-flight. */
    public long depth() {
        Long size = redis.opsForStream().size(props.key());
        return size == null ? 0 : size;
    }

    /** Creates the consumer group (and the stream) if missing. Safe to call from every replica. */
    public void ensureGroup() {
        byte[] key = props.key().getBytes(StandardCharsets.UTF_8);
        try {
            redis.execute((RedisCallback<String>) (RedisConnection c) ->
                    c.streamCommands().xGroupCreate(key, props.group(), ReadOffset.from("0"), true));
            log.info("created consumer group {} on stream {}", props.group(), props.key());
        } catch (DataAccessException e) {
            if (!String.valueOf(e.getMostSpecificCause().getMessage()).contains("BUSYGROUP")) {
                throw e;
            }
        }
    }
}
