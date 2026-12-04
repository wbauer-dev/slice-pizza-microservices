package demo.slice.delivery;

import demo.slice.contracts.Event;
import demo.slice.contracts.Event.DeliveryAssigned;
import demo.slice.contracts.Event.DeliveryDelivered;
import demo.slice.contracts.Event.DeliveryPickedUp;
import demo.slice.contracts.Event.DeliveryPosition;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * One step of the courier simulation, free of Spring and the database so it can be tested directly.
 * Couriers wait at the pizzeria, get assigned the oldest waiting delivery, pick it up after a short handover,
 * ride there, and ride back. While moving they report their position on every tick.
 */
final class Dispatcher {

    record Settings(GeoPoint pizzeria, double metersPerSecond, Duration handover) {

        Duration travelTime(Route route) {
            return Duration.ofMillis(Math.round(route.lengthMeters() / metersPerSecond * 1000));
        }
    }

    private Dispatcher() {
    }

    static List<Event> tick(Settings settings, List<Courier> couriers, List<Delivery> waiting,
            Function<UUID, Delivery> deliveryById, Instant now) {
        List<Event> events = new ArrayList<>();
        List<Courier> sorted = couriers.stream().sorted(Comparator.comparing(Courier::getId)).toList();

        for (Courier courier : sorted) {
            switch (courier.getStatus()) {
                case ASSIGNED -> {
                    if (now.isBefore(courier.getAssignedAt().plus(settings.handover()))) {
                        break;
                    }
                    Delivery delivery = deliveryById.apply(courier.getDeliveryId());
                    delivery.pickedUp(now);
                    Route route = Route.between(settings.pizzeria(), delivery.destination(),
                            delivery.getOrderId().getLeastSignificantBits());
                    courier.startRoute(Courier.Status.DELIVERING, route, settings.travelTime(route), now);
                    events.add(new DeliveryPickedUp(delivery.getOrderId(), courier.getId(), delivery.getCustomerId()));
                    events.add(position(courier, delivery, now));
                }
                case DELIVERING -> {
                    Delivery delivery = deliveryById.apply(courier.getDeliveryId());
                    if (courier.advance(now)) {
                        delivery.delivered(now);
                        events.add(position(courier, delivery, now));
                        events.add(new DeliveryDelivered(delivery.getOrderId(), courier.getId(), delivery.getCustomerId()));
                        Route back = courier.currentRoute().reversed();
                        courier.startRoute(Courier.Status.RETURNING, back, settings.travelTime(back), now);
                    } else {
                        events.add(position(courier, delivery, now));
                    }
                }
                case RETURNING -> {
                    if (courier.advance(now)) {
                        courier.arrivedHome(settings.pizzeria());
                    }
                    events.add(position(courier, null, now));
                }
                case IDLE -> {
                    // waits at the pizzeria
                }
            }
        }

        var queue = new ArrayDeque<>(waiting);
        for (Courier courier : sorted) {
            if (courier.getStatus() != Courier.Status.IDLE || queue.isEmpty()) {
                continue;
            }
            Delivery delivery = queue.poll();
            courier.assign(delivery.getId(), now);
            delivery.assignTo(courier.getId());
            events.add(new DeliveryAssigned(delivery.getOrderId(), courier.getId(), courier.getName(), delivery.getCustomerId()));
        }
        return events;
    }

    /** On the way back the courier belongs to nobody: orderId and customerId are null. */
    private static DeliveryPosition position(Courier courier, Delivery delivery, Instant now) {
        GeoPoint p = courier.position();
        return delivery == null
                ? new DeliveryPosition(null, courier.getId(), null, p.lat(), p.lng(), courier.remainingSeconds(now))
                : new DeliveryPosition(delivery.getOrderId(), courier.getId(), delivery.getCustomerId(), p.lat(), p.lng(),
                        delivery.getStatus() == Delivery.Status.DELIVERED ? 0 : courier.remainingSeconds(now));
    }
}
