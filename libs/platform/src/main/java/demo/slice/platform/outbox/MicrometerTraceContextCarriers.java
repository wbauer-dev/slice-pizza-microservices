package demo.slice.platform.outbox;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;

/** Factory so that code outside this package never touches Micrometer Tracing classes (optional dependency). */
public final class MicrometerTraceContextCarriers {

    private MicrometerTraceContextCarriers() {
    }

    public static TraceContextCarrier create(Tracer tracer, Propagator propagator) {
        return new MicrometerTraceContextCarrier(tracer, propagator);
    }
}
