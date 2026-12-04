package demo.slice.order;

import demo.slice.contracts.Event.OrderStatusChanged;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/** pizza.orders{status, reason}: how many orders reached which status (Grafana "Slice" dashboard). */
@Component
class OrderMetrics {

    private final MeterRegistry registry;

    OrderMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    void count(OrderStatusChanged change) {
        registry.counter("pizza.orders",
                "status", change.status().name(),
                "reason", change.cancelReason() == null ? "none" : change.cancelReason().name())
                .increment();
    }
}
