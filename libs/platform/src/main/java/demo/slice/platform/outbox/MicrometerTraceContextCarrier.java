package demo.slice.platform.outbox;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.Map;

/** {@link TraceContextCarrier} on Micrometer Tracing (W3C propagation, as configured by Spring Boot). */
class MicrometerTraceContextCarrier implements TraceContextCarrier {

    private static final String TRACEPARENT = "traceparent";

    private final Tracer tracer;
    private final Propagator propagator;

    MicrometerTraceContextCarrier(Tracer tracer, Propagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Override
    public String capture() {
        var context = tracer.currentTraceContext().context();
        if (context == null) {
            return null;
        }
        Map<String, String> carrier = new HashMap<>();
        propagator.inject(context, carrier, Map::put);
        return carrier.get(TRACEPARENT);
    }

    @Override
    public void runWithin(String traceparent, String spanName, String orderId, Runnable action) {
        if (traceparent == null) {
            action.run();
            return;
        }
        Span span = propagator.extract(Map.of(TRACEPARENT, traceparent), Map::get)
                .name(spanName)
                .kind(Span.Kind.PRODUCER)
                .tag("order.id", orderId == null ? "none" : orderId)
                .start();
        try (var scope = tracer.withSpan(span)) {
            action.run();
        } catch (RuntimeException e) {
            span.error(e);
            throw e;
        } finally {
            span.end();
        }
    }
}
