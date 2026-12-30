package dev.og.common.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderEntity {

    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String item;

    @Column(nullable = false)
    private int qty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamptz")
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamptz")
    private Instant updatedAt;

    protected OrderEntity() {
    }

    public OrderEntity(String item, int qty) {
        this.id = UUID.randomUUID();
        this.item = item;
        this.qty = qty;
        this.status = OrderStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    /** Increments and returns the attempt count. Persisted, so the retry bound survives pod death. */
    public int recordAttempt() {
        updatedAt = Instant.now();
        return ++attempts;
    }

    public void markPaid() {
        status = OrderStatus.PAID;
        lastError = null;
        updatedAt = Instant.now();
    }

    public void markFailed(String error, boolean deadLetter) {
        lastError = error == null || error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
        if (deadLetter) {
            status = OrderStatus.DEAD_LETTER;
        }
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getItem() { return item; }
    public int getQty() { return qty; }
    public OrderStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
