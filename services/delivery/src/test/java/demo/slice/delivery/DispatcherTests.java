package demo.slice.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import demo.slice.contracts.Event;
import demo.slice.contracts.Event.DeliveryAssigned;
import demo.slice.contracts.Event.DeliveryDelivered;
import demo.slice.contracts.Event.DeliveryPickedUp;
import demo.slice.contracts.Event.DeliveryPosition;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DispatcherTests {

    private final GeoPoint pizzeria = new GeoPoint(48.2082, 16.3738);
    private final Dispatcher.Settings settings = new Dispatcher.Settings(pizzeria, 100, Duration.ofSeconds(3));
    private final Instant t0 = Instant.parse("2026-12-04T19:00:00Z");
    private final Map<UUID, Delivery> deliveries = new HashMap<>();

    private Delivery delivery(GeoPoint to, Instant created) {
        var d = new Delivery(UUID.randomUUID(), "anna", "Anna", "Somewhere", to, created);
        deliveries.put(d.getId(), d);
        return d;
    }

    private List<Event> tick(List<Courier> couriers, Instant now) {
        var waiting = new ArrayList<>(deliveries.values().stream()
                .filter(d -> d.getStatus() == Delivery.Status.WAITING)
                .sorted((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()))
                .toList());
        return Dispatcher.tick(settings, couriers, waiting, deliveries::get, now);
    }

    @Test
    void courierAssignsPicksUpDeliversAndReturns() {
        var courier = new Courier("c1", "Mia", pizzeria);
        var delivery = delivery(new GeoPoint(48.2155, 16.3858), t0);
        var couriers = List.of(courier);

        assertThat(tick(couriers, t0)).singleElement().isInstanceOfSatisfying(DeliveryAssigned.class,
                e -> assertThat(e.courierName()).isEqualTo("Mia"));
        assertThat(tick(couriers, t0.plusSeconds(2))).as("handover").isEmpty();

        var pickup = tick(couriers, t0.plusSeconds(3));
        assertThat(pickup).hasSize(2).first().isInstanceOf(DeliveryPickedUp.class);
        int eta = ((DeliveryPosition) pickup.get(1)).etaSeconds();
        assertThat(eta).isBetween(10, 25); // ~1.7 km at 100 m/s

        var halfway = tick(couriers, t0.plusSeconds(3 + eta / 2));
        assertThat(halfway).singleElement().isInstanceOfSatisfying(DeliveryPosition.class, p -> {
            assertThat(p.customerId()).isEqualTo("anna");
            assertThat(p.etaSeconds()).isLessThan(eta);
        });

        var arrival = tick(couriers, t0.plusSeconds(3 + eta));
        assertThat(arrival).last().isInstanceOf(DeliveryDelivered.class);
        assertThat(delivery.getStatus()).isEqualTo(Delivery.Status.DELIVERED);
        assertThat(courier.getStatus()).isEqualTo(Courier.Status.RETURNING);

        var back = tick(couriers, t0.plusSeconds(3 + 2L * eta + 1));
        assertThat(back).singleElement().isInstanceOfSatisfying(DeliveryPosition.class,
                p -> assertThat(p.orderId()).as("on the way back nobody's order").isNull());
        assertThat(courier.getStatus()).isEqualTo(Courier.Status.IDLE);
        assertThat(courier.position()).isEqualTo(pizzeria);
    }

    @Test
    void ordersWaitForAFreeCourierOldestFirst() {
        var courier = new Courier("c1", "Mia", pizzeria);
        var first = delivery(new GeoPoint(48.21, 16.37), t0);
        var second = delivery(new GeoPoint(48.20, 16.38), t0.plusSeconds(1));

        var events = tick(List.of(courier), t0.plusSeconds(2));

        assertThat(events).singleElement().isInstanceOfSatisfying(DeliveryAssigned.class,
                e -> assertThat(e.orderId()).isEqualTo(first.getOrderId()));
        assertThat(second.getStatus()).isEqualTo(Delivery.Status.WAITING);
    }
}
