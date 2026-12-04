package demo.slice.contracts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Events announce something that has happened. Events relevant to a customer carry the customerId. */
public sealed interface Event extends PizzaMessage {

    // payment
    record PaymentAuthorized(UUID orderId, UUID paymentId) implements Event {
    }

    record PaymentDeclined(UUID orderId, String reason) implements Event {
    }

    record PaymentRefunded(UUID orderId, UUID paymentId) implements Event {
    }

    // kitchen
    record KitchenAccepted(UUID orderId, UUID ticketId) implements Event {
    }

    record KitchenRejected(UUID orderId, String reason, List<String> missingIngredients) implements Event {
    }

    record KitchenStarted(UUID orderId, int oven) implements Event {
    }

    record KitchenReady(UUID orderId) implements Event {
    }

    /**
     * An ingredient ran out or is back. Not about a single order; the catalog uses it to mark pizzas as sold out.
     * Its type "kitchen.stock.changed" deliberately has three words, so "kitchen.*" bindings do not match it.
     */
    record IngredientStockChanged(String ingredient, boolean available, Instant at) implements Event {

        @Override
        public UUID orderId() {
            return null;
        }
    }

    // delivery
    record DeliveryAssigned(UUID orderId, String courierId, String courierName, String customerId) implements Event {
    }

    record DeliveryPickedUp(UUID orderId, String courierId, String customerId) implements Event {
    }

    /** Sent about once per second per courier; transient. orderId and customerId are null on the way back. */
    record DeliveryPosition(UUID orderId, String courierId, String customerId, double lat, double lng, int etaSeconds)
            implements Event {
    }

    record DeliveryDelivered(UUID orderId, String courierId, String customerId) implements Event {
    }

    // order
    record OrderStatusChanged(UUID orderId, String customerId, OrderStatus status, OrderStatus previousStatus,
            CancelReason cancelReason, Instant at) implements Event {
    }
}
