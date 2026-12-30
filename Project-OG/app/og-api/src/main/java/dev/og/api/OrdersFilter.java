package dev.og.api;

import dev.og.api.chaos.ChaosService;
import dev.og.api.chaos.ChaosState;
import dev.og.common.OgMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Wraps every /orders request: applies the latency and error chaos levers, and records
 * og.order.duration around the whole thing so injected latency and errors show in the SLOs.
 */
@Component
public class OrdersFilter extends OncePerRequestFilter {

    private final ChaosService chaos;
    private final MeterRegistry registry;

    OrdersFilter(ChaosService chaos, MeterRegistry registry) {
        this.chaos = chaos;
        this.registry = registry;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.equals("/orders") || path.startsWith("/orders/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Timer.Sample sample = Timer.start(registry);
        boolean failed = false;
        try {
            ChaosState state = chaos.current();
            if (state.latencyMs() > 0) {
                sleep(state.latencyMs());
            }
            if (state.errorPct() > 0 && ThreadLocalRandom.current().nextInt(100) < state.errorPct()) {
                res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.getWriter().write("{\"error\":\"chaos: injected failure\"}");
                return;
            }
            chain.doFilter(req, res);
        } catch (IOException | ServletException | RuntimeException e) {
            failed = true;
            throw e;
        } finally {
            int status = failed ? 500 : res.getStatus();
            sample.stop(Timer.builder(OgMetrics.ORDER_DURATION)
                    .description("Time to serve /orders requests, including injected chaos")
                    .tag("method", req.getMethod())
                    .tag("outcome", status >= 500 ? "error" : status >= 400 ? "client_error" : "success")
                    .publishPercentileHistogram()
                    .serviceLevelObjectives(Duration.ofMillis(500))
                    .register(registry));
        }
    }

    private static void sleep(long ms) throws ServletException {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServletException(e);
        }
    }
}
