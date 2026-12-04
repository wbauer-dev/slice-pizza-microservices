package demo.slice.kitchen;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.List;
import org.springframework.stereotype.Component;

/** pizza.kitchen.tickets{status} and pizza.kitchen.ovens.busy, read from the database on every metrics export. */
@Component
class KitchenMetrics implements MeterBinder {

    private final TicketRepository tickets;
    private final KitchenProperties properties;

    KitchenMetrics(TicketRepository tickets, KitchenProperties properties) {
        this.tickets = tickets;
        this.properties = properties;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (Ticket.Status status : List.of(Ticket.Status.QUEUED, Ticket.Status.BAKING, Ticket.Status.READY)) {
            Gauge.builder("pizza.kitchen.tickets", () -> tickets.countByStatus(status))
                    .tag("status", status.name())
                    .register(registry);
        }
        Gauge.builder("pizza.kitchen.ovens", properties::ovens).description("ovens in the kitchen").register(registry);
    }
}
