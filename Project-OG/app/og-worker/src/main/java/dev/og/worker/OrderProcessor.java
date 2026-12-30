package dev.og.worker;

import dev.og.common.OgMetrics;
import dev.og.common.order.OrderEntity;
import dev.og.common.order.OrderRepository;
import dev.og.common.order.OrderStatus;
import dev.og.worker.PaymentSimulator.PaymentFailedException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Charges one order with bounded retries and exponential backoff, then dead-letters it.
 * The attempt count is persisted before each try, so the bound holds across redeliveries.
 */
@Component
public class OrderProcessor {

    public enum Outcome { PAID, DEAD_LETTER, DUPLICATE, UNKNOWN_ORDER }

    private static final Logger log = LoggerFactory.getLogger(OrderProcessor.class);

    private final OrderRepository repo;
    private final PaymentSimulator payment;
    private final WorkerProperties props;
    private final Counter paid;
    private final Counter deadLettered;

    OrderProcessor(OrderRepository repo, PaymentSimulator payment, WorkerProperties props, MeterRegistry registry) {
        this.repo = repo;
        this.payment = payment;
        this.props = props;
        this.paid = Counter.builder(OgMetrics.ORDERS).tag("status", "paid").register(registry);
        this.deadLettered = Counter.builder(OgMetrics.ORDERS).tag("status", "dead_letter").register(registry);
    }

    /** @throws InterruptedException on shutdown; the caller must leave the message unacknowledged. */
    public Outcome process(UUID orderId) throws InterruptedException {
        while (true) {
            OrderEntity order = repo.findById(orderId).orElse(null);
            if (order == null) {
                log.warn("order {} not found, dropping message", orderId);
                return Outcome.UNKNOWN_ORDER;
            }
            if (order.getStatus() != OrderStatus.PENDING) {
                log.info("order {} already {}, skipping redelivery", orderId, order.getStatus());
                return Outcome.DUPLICATE;
            }
            if (order.getAttempts() >= props.maxAttempts()) {
                return deadLetter(order, "retry budget exhausted before this delivery");
            }
            int attempt = order.recordAttempt();
            repo.save(order);
            try {
                payment.charge();
                order.markPaid();
                repo.save(order);
                paid.increment();
                log.info("processed order id={} attempt={}", orderId, attempt);
                return Outcome.PAID;
            } catch (PaymentFailedException e) {
                if (attempt >= props.maxAttempts()) {
                    return deadLetter(order, e.getMessage());
                }
                order.markFailed(e.getMessage(), false);
                repo.save(order);
                log.warn("payment failed id={} attempt={}/{}, retrying in {}", orderId, attempt,
                        props.maxAttempts(), props.backoff(attempt));
                Thread.sleep(props.backoff(attempt).toMillis());
            }
        }
    }

    private Outcome deadLetter(OrderEntity order, String error) {
        order.markFailed(error, true);
        repo.save(order);
        deadLettered.increment();
        log.error("order {} dead-lettered after {} attempts: {}", order.getId(), order.getAttempts(), error);
        return Outcome.DEAD_LETTER;
    }
}
