package demo.slice.contracts;

import static java.util.Map.entry;

import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.Command.DispatchDelivery;
import demo.slice.contracts.Command.PrepareOrder;
import demo.slice.contracts.Command.RefundPayment;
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
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The single source of truth for message type names. The type name is also the routing key and travels
 * in the AMQP "type" property and the "__TypeId__" header, so consumers never depend on Java class names.
 */
public final class MessageTypes {

    private static final Map<Class<? extends PizzaMessage>, String> TYPES = Map.ofEntries(
            entry(AuthorizePayment.class, "payment.authorize"),
            entry(RefundPayment.class, "payment.refund"),
            entry(PrepareOrder.class, "kitchen.prepare"),
            entry(DispatchDelivery.class, "delivery.dispatch"),
            entry(PaymentAuthorized.class, "payment.authorized"),
            entry(PaymentDeclined.class, "payment.declined"),
            entry(PaymentRefunded.class, "payment.refunded"),
            entry(KitchenAccepted.class, "kitchen.accepted"),
            entry(KitchenRejected.class, "kitchen.rejected"),
            entry(KitchenStarted.class, "kitchen.started"),
            entry(KitchenReady.class, "kitchen.ready"),
            entry(IngredientStockChanged.class, "kitchen.stock.changed"),
            entry(DeliveryAssigned.class, "delivery.assigned"),
            entry(DeliveryPickedUp.class, "delivery.picked-up"),
            entry(DeliveryPosition.class, "delivery.position"),
            entry(DeliveryDelivered.class, "delivery.delivered"),
            entry(OrderStatusChanged.class, "order.status-changed"));

    private static final Map<String, Class<?>> CLASSES = TYPES.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));

    private MessageTypes() {
    }

    public static String typeOf(PizzaMessage message) {
        return typeOf(message.getClass());
    }

    public static String typeOf(Class<?> messageClass) {
        String type = TYPES.get(messageClass);
        if (type == null) {
            throw new IllegalArgumentException("Unknown message class " + messageClass.getName());
        }
        return type;
    }

    /** type name → class, for the JSON message converter. */
    public static Map<String, Class<?>> idClassMapping() {
        return CLASSES;
    }
}
