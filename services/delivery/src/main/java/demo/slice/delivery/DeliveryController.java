package demo.slice.delivery;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/delivery")
class DeliveryController {

    private final CourierRepository couriers;
    private final DeliveryRepository deliveries;
    private final DeliveryProperties properties;
    private final Clock clock;

    DeliveryController(CourierRepository couriers, DeliveryRepository deliveries, DeliveryProperties properties, Clock clock) {
        this.couriers = couriers;
        this.deliveries = deliveries;
        this.properties = properties;
        this.clock = clock;
    }

    /** Public: where the pizzeria is (map centre, delivery area). */
    @GetMapping("/pizzeria")
    GeoPoint pizzeria() {
        return properties.pizzeria().location();
    }

    /** The delivery of one order, with route and live courier position for the tracking map. */
    @GetMapping("/orders/{orderId}")
    @Transactional(readOnly = true)
    DeliveryView delivery(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        var delivery = deliveries.findByOrderId(orderId)
                .filter(d -> d.getCustomerId().equals(jwt.getSubject()) || isStaff(jwt))
                .orElseThrow(() -> notFound(orderId));
        var courier = delivery.getCourierId() == null ? null : couriers.findById(delivery.getCourierId()).orElse(null);
        boolean onTheWay = delivery.getStatus() == Delivery.Status.ON_THE_WAY && courier != null
                && courier.getStatus() == Courier.Status.DELIVERING;
        return new DeliveryView(orderId, delivery.getStatus(), delivery.getAddressLabel(), delivery.destination(),
                properties.pizzeria().location(),
                courier == null || delivery.getStatus() == Delivery.Status.DELIVERED ? null : CourierView.of(courier),
                onTheWay ? courier.currentRoute().points() : null,
                onTheWay ? courier.remainingSeconds(Instant.now(clock)) : null,
                delivery.getDeliveredAt());
    }

    /** All couriers, for the kitchen and the ops panel. */
    @GetMapping("/couriers")
    @Transactional(readOnly = true)
    List<CourierView> couriers() {
        return couriers.findAllByOrderByIdAsc().stream().map(CourierView::of).toList();
    }

    private static boolean isStaff(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && (roles.contains("admin") || roles.contains("kitchen"));
    }

    private static ErrorResponseException notFound(UUID orderId) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No delivery for order " + orderId);
        problem.setType(URI.create("urn:slice:delivery:not-found"));
        return new ErrorResponseException(HttpStatus.NOT_FOUND, problem, null);
    }

    record DeliveryView(UUID orderId, Delivery.Status status, String addressLabel, GeoPoint destination,
            GeoPoint pizzeria, CourierView courier, List<GeoPoint> route, Integer etaSeconds, Instant deliveredAt) {
    }

    record CourierView(String id, String name, Courier.Status status, GeoPoint position) {

        static CourierView of(Courier c) {
            return new CourierView(c.getId(), c.getName(), c.getStatus(), c.position());
        }
    }
}
