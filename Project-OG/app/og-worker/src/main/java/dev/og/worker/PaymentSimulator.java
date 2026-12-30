package dev.og.worker;

import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/** Stands in for a payment provider: fixed latency, configurable decline rate. */
@Component
public class PaymentSimulator {

    public static class PaymentFailedException extends Exception {
        public PaymentFailedException(String message) {
            super(message);
        }
    }

    private final WorkerProperties props;

    PaymentSimulator(WorkerProperties props) {
        this.props = props;
    }

    public void charge() throws InterruptedException, PaymentFailedException {
        latency();
        if (ThreadLocalRandom.current().nextInt(100) < props.paymentFailurePct()) {
            throw new PaymentFailedException("payment declined (simulated)");
        }
    }

    public void latency() throws InterruptedException {
        Thread.sleep(props.paymentLatency().toMillis());
    }
}
