package dev.og.common.order;

import java.time.Instant;
import java.util.UUID;

public record OrderResponse(UUID id, String item, int qty, OrderStatus status, int attempts,
                            String lastError, Instant createdAt, Instant updatedAt) {

    public static OrderResponse from(OrderEntity o) {
        return new OrderResponse(o.getId(), o.getItem(), o.getQty(), o.getStatus(), o.getAttempts(),
                o.getLastError(), o.getCreatedAt(), o.getUpdatedAt());
    }
}
