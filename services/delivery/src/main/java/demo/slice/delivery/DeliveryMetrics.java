package demo.slice.delivery;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

/** pizza.delivery.couriers{status} and pizza.delivery.waiting, read from the database on every metrics export. */
@Component
class DeliveryMetrics implements MeterBinder {

    private final CourierRepository couriers;
    private final DeliveryRepository deliveries;

    DeliveryMetrics(CourierRepository couriers, DeliveryRepository deliveries) {
        this.couriers = couriers;
        this.deliveries = deliveries;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (Courier.Status status : Courier.Status.values()) {
            Gauge.builder("pizza.delivery.couriers", () -> couriers.countByStatus(status))
                    .tag("status", status.name())
                    .register(registry);
        }
        Gauge.builder("pizza.delivery.waiting", () -> deliveries.countByStatus(Delivery.Status.WAITING))
                .description("deliveries waiting for a courier")
                .register(registry);
    }
}
