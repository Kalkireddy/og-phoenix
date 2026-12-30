package dev.og.worker;

import dev.og.common.OgMetrics;
import dev.og.common.stream.OrderStream;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Single-threaded consumer-group reader. A message is XACKed (and XDELed) only after it is
 * fully handled; anything else stays in the pending-entries list. Pending entries idle longer
 * than claim-min-idle — left by a reclaimed Spot node, say — are claimed at startup and then
 * every claim-interval.
 *
 * <p>On SIGTERM the current message gets until shutdown-timeout to finish. After that the thread
 * is interrupted and the message is re-added to the stream for another worker.
 */
@Component
public class StreamConsumer implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(StreamConsumer.class);
    private static final int CLAIM_BATCH = 100;

    private final StreamOperations<String, Object, Object> ops;
    private final OrderStream stream;
    private final OrderProcessor processor;
    private final PaymentSimulator payment;
    private final WorkerProperties props;
    private final Tracer tracer;
    private final Propagator propagator;
    private final MeterRegistry registry;

    private volatile boolean running;
    private Thread thread;

    StreamConsumer(StringRedisTemplate redis, OrderStream stream, OrderProcessor processor, PaymentSimulator payment,
                   WorkerProperties props, Tracer tracer, Propagator propagator, MeterRegistry registry) {
        this.ops = redis.opsForStream();
        this.stream = stream;
        this.processor = processor;
        this.payment = payment;
        this.props = props;
        this.tracer = tracer;
        this.propagator = propagator;
        this.registry = registry;
    }

    @Override
    public boolean isAutoStartup() {
        return props.autoStart();
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        stream.ensureGroup();
        running = true;
        thread = Thread.ofPlatform().name("og-stream-consumer").start(this::loop);
        log.info("consuming {} as {}/{}", stream.key(), stream.group(), props.consumerName());
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        try {
            thread.join(props.shutdownTimeout());
            if (thread.isAlive()) {
                log.warn("in-flight message did not finish within {}, interrupting", props.shutdownTimeout());
                thread.interrupt();
                thread.join(Duration.ofSeconds(3));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("stream consumer stopped");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @SuppressWarnings("unchecked") // varargs StreamOffset<String>[]
    private void loop() {
        Instant nextClaim = Instant.MIN; // claim immediately on startup
        Consumer consumer = Consumer.from(stream.group(), props.consumerName());
        StreamReadOptions read = StreamReadOptions.empty().count(1).block(props.pollTimeout());
        while (running) {
            try {
                if (Instant.now().isAfter(nextClaim)) {
                    claimStale();
                    nextClaim = Instant.now().plus(props.claimInterval());
                }
                List<MapRecord<String, Object, Object>> records =
                        ops.read(consumer, read, StreamOffset.create(stream.key(), ReadOffset.lastConsumed()));
                if (records != null) {
                    records.forEach(this::handle);
                }
            } catch (RuntimeException e) {
                if (!running) {
                    break;
                }
                log.warn("stream read failed, backing off: {}", e.getMessage());
                if (String.valueOf(e.getMessage()).contains("NOGROUP")) {
                    recreateGroup(); // Redis restarted without persistence
                }
                pause();
            }
        }
    }

    private void recreateGroup() {
        try {
            stream.ensureGroup();
        } catch (RuntimeException e) {
            log.warn("could not recreate consumer group: {}", e.getMessage());
        }
    }

    /** Claims pending entries idle past claim-min-idle, whichever consumer held them. */
    int claimStale() {
        RecordId[] stale = ops.pending(stream.key(), stream.group(), Range.unbounded(), CLAIM_BATCH).stream()
                .filter(p -> p.getElapsedTimeSinceLastDelivery().compareTo(props.claimMinIdle()) >= 0)
                .map(PendingMessage::getId)
                .toArray(RecordId[]::new);
        if (stale.length == 0) {
            return 0;
        }
        List<MapRecord<String, Object, Object>> claimed =
                ops.claim(stream.key(), stream.group(), props.consumerName(), props.claimMinIdle(), stale);
        log.info("claimed {} stale pending entries", claimed.size());
        for (MapRecord<String, Object, Object> record : claimed) {
            if (!running) {
                break;
            }
            handle(record);
        }
        return claimed.size();
    }

    private void handle(MapRecord<String, Object, Object> record) {
        Map<Object, Object> fields = record.getValue();
        String type = str(fields.get(OrderStream.FIELD_TYPE));
        Span span = propagator.extract(fields, (c, k) -> str(c.get(k)))
                .name("og.worker.process").tag("og.message.type", String.valueOf(type)).start();
        Timer.Sample sample = Timer.start(registry);
        String outcome = "error";
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            if (OrderStream.TYPE_FLOOD.equals(type)) {
                payment.latency();
                outcome = "flood";
            } else if (OrderStream.TYPE_ORDER.equals(type) && parseUuid(fields.get(OrderStream.FIELD_ORDER_ID)) != null) {
                outcome = processor.process(parseUuid(fields.get(OrderStream.FIELD_ORDER_ID))).name().toLowerCase();
            } else {
                log.warn("dropping malformed message {}: {}", record.getId(), fields);
                outcome = "malformed";
            }
            complete(record);
        } catch (InterruptedException e) {
            outcome = "requeued";
            requeue(record);
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            // Left pending: claimed again after claim-min-idle, by this worker or another.
            span.error(e);
            log.error("failed to process message {}, leaving it pending", record.getId(), e);
        } finally {
            sample.stop(Timer.builder(OgMetrics.WORKER_TASK_DURATION)
                    .description("Time to handle one stream message")
                    .tag("type", type == null ? "unknown" : type)
                    .tag("outcome", outcome)
                    .register(registry));
            span.end();
        }
    }

    private void complete(MapRecord<String, Object, Object> record) {
        ops.acknowledge(stream.key(), stream.group(), record.getId());
        ops.delete(stream.key(), record.getId());
    }

    private void requeue(MapRecord<String, Object, Object> record) {
        try {
            ops.add(StreamRecords.newRecord().in(stream.key()).ofMap(record.getValue()));
            complete(record);
            log.info("shutdown: re-queued message {}", record.getId());
        } catch (RuntimeException e) {
            log.warn("shutdown: re-queue of {} failed, it stays pending for another worker to claim", record.getId());
        }
    }

    private static UUID parseUuid(Object value) {
        try {
            return value == null ? null : UUID.fromString(value.toString());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static void pause() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
