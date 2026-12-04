package demo.slice.notification;

import demo.slice.contracts.Event;
import demo.slice.contracts.Event.DeliveryAssigned;
import demo.slice.contracts.Event.DeliveryDelivered;
import demo.slice.contracts.Event.DeliveryPickedUp;
import demo.slice.contracts.Event.DeliveryPosition;
import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.contracts.Event.KitchenAccepted;
import demo.slice.contracts.Event.KitchenReady;
import demo.slice.contracts.Event.KitchenRejected;
import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.Event.OrderStatusChanged;
import demo.slice.contracts.Event.PaymentAuthorized;
import demo.slice.contracts.Event.PaymentDeclined;
import demo.slice.contracts.Event.PaymentRefunded;
import java.util.Optional;

/** Who may see which event. Kept free of Spring so the rules are easy to read and test. */
final class Audience {

    private Audience() {
    }

    /** The customer an event is about, if a customer may see it at all. */
    static Optional<String> customerOf(Event event) {
        return Optional.ofNullable(switch (event) {
            case OrderStatusChanged e -> e.customerId();
            case DeliveryAssigned e -> e.customerId();
            case DeliveryPickedUp e -> e.customerId();
            case DeliveryPosition e -> e.customerId();
            case DeliveryDelivered e -> e.customerId();
            case PaymentAuthorized e -> null;
            case PaymentDeclined e -> null;
            case PaymentRefunded e -> null;
            case KitchenAccepted e -> null;
            case KitchenRejected e -> null;
            case KitchenStarted e -> null;
            case KitchenReady e -> null;
            case IngredientStockChanged e -> null;
        });
    }

    static boolean forCustomer(Event event, String customerId) {
        return customerOf(event).map(customerId::equals).orElse(false);
    }

    /** The kitchen board refreshes on kitchen events (incl. stock), pick-ups and order changes (e.g. cancellations). */
    static boolean forKitchen(Event event) {
        return switch (event) {
            case KitchenAccepted e -> true;
            case KitchenRejected e -> true;
            case KitchenStarted e -> true;
            case KitchenReady e -> true;
            case IngredientStockChanged e -> true;
            case DeliveryPickedUp e -> true;
            case OrderStatusChanged e -> true;
            default -> false;
        };
    }
}
