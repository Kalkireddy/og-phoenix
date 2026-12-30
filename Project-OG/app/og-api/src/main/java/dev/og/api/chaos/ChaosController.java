package dev.og.api.chaos;

import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Demo levers. Disable with OG_API_CHAOS_ENABLED=false (og-prod). */
@RestController
@RequestMapping("/chaos")
@ConditionalOnProperty(name = "og.api.chaos-enabled", havingValue = "true", matchIfMissing = true)
public class ChaosController {

    private final ChaosService chaos;
    private final LeakWatcher leak;

    ChaosController(ChaosService chaos, LeakWatcher leak) {
        this.chaos = chaos;
        this.leak = leak;
    }

    @GetMapping
    ChaosState state() {
        return chaos.current();
    }

    @PostMapping("/latency")
    ChaosState latency(@RequestParam long ms) {
        chaos.setLatency(ms);
        return chaos.current();
    }

    @PostMapping("/errors")
    ChaosState errors(@RequestParam int pct) {
        chaos.setErrors(pct);
        return chaos.current();
    }

    @PostMapping("/flood")
    ResponseEntity<Map<String, Integer>> flood(@RequestParam int n) {
        return ResponseEntity.accepted().body(Map.of("published", chaos.flood(n)));
    }

    @PostMapping("/leak")
    ResponseEntity<ChaosState> leak() {
        chaos.startLeak();
        return ResponseEntity.accepted().body(chaos.current());
    }

    @DeleteMapping
    Map<String, Object> reset() {
        long removed = chaos.reset();
        leak.release();
        return Map.of("state", chaos.current(), "floodMessagesRemoved", removed);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
