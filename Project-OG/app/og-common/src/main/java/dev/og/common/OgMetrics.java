package dev.og.common;

/** Metric names the alert and the dashboard depend on. Renaming one breaks them. */
public final class OgMetrics {
    public static final String ORDERS = "og.orders";
    public static final String ORDER_DURATION = "og.order.duration";
    public static final String QUEUE_DEPTH = "og.queue.depth";
    public static final String WORKER_TASK_DURATION = "og.worker.task.duration";

    private OgMetrics() {
    }
}
