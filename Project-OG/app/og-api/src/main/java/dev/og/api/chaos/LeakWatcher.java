package dev.og.api.chaos;

import dev.og.api.ApiProperties;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * While the leak flag is set in Redis, retains another chunk of heap every second until the
 * JVM runs out. The flag survives pod restarts, so a leaking pod keeps crashing until
 * DELETE /chaos — the OOMKill loop the runbook is written against.
 */
@Component
public class LeakWatcher {

    private static final Logger log = LoggerFactory.getLogger(LeakWatcher.class);

    private final List<byte[]> retained = new ArrayList<>();
    private final ChaosService chaos;
    private final ApiProperties props;

    LeakWatcher(ChaosService chaos, ApiProperties props) {
        this.chaos = chaos;
        this.props = props;
    }

    @Scheduled(fixedDelay = 1000)
    public void tick() {
        try {
            if (!chaos.current().leaking()) {
                release();
                return;
            }
        } catch (RuntimeException e) {
            return; // Redis unavailable: leave the leak where it is.
        }
        byte[] chunk = new byte[(int) props.leakChunk().toBytes()];
        java.util.Arrays.fill(chunk, (byte) 1); // touch every page so RSS grows, not just reserved heap
        synchronized (retained) {
            retained.add(chunk);
            log.warn("chaos: leaked {} chunks ({} MB retained)", retained.size(),
                    retained.size() * props.leakChunk().toMegabytes());
        }
    }

    public void release() {
        synchronized (retained) {
            if (!retained.isEmpty()) {
                log.info("chaos: releasing {} leaked chunks", retained.size());
                retained.clear();
            }
        }
    }

    public int retainedChunks() {
        synchronized (retained) {
            return retained.size();
        }
    }
}
