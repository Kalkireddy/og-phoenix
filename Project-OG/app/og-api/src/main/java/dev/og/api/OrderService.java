package dev.og.api;

import dev.og.common.OgMetrics;
import dev.og.common.order.OrderEntity;
import dev.og.common.order.OrderRepository;
import dev.og.common.order.OrderRequest;
import dev.og.common.order.OrderResponse;
import dev.og.common.order.PageResponse;
import dev.og.common.stream.OrderStream;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository repo;
    private final OrderStream stream;
    private final Counter created;

    OrderService(OrderRepository repo, OrderStream stream, MeterRegistry registry) {
        this.repo = repo;
        this.stream = stream;
        this.created = Counter.builder(OgMetrics.ORDERS).tag("status", "created").register(registry);
    }

    /**
     * Commits the row, then publishes. If the publish fails the order stays PENDING with no
     * message (no outbox here); the caller gets a 5xx and can retry.
     */
    public OrderResponse create(OrderRequest req) {
        OrderEntity order = repo.save(new OrderEntity(req.item(), req.qty()));
        stream.publishOrder(order.getId());
        created.increment();
        log.info("order created id={} item={} qty={}", order.getId(), order.getItem(), order.getQty());
        return OrderResponse.from(order);
    }

    public Optional<OrderResponse> get(UUID id) {
        return repo.findById(id).map(OrderResponse::from);
    }

    public PageResponse<OrderResponse> list(int page, int size) {
        Page<OrderEntity> p = repo.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResponse<>(p.map(OrderResponse::from).getContent(), page, size, p.getTotalElements());
    }
}
