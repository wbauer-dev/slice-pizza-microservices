package demo.slice.contracts;

/** Names of exchanges and queues. The topology itself is declared in the platform library. */
public final class Messaging {

    public static final String COMMANDS_EXCHANGE = "pizza.commands";
    public static final String EVENTS_EXCHANGE = "pizza.events";
    public static final String DEAD_LETTER_EXCHANGE = "pizza.dlx";

    public static final String PAYMENT_COMMANDS = "payment.commands";
    public static final String KITCHEN_COMMANDS = "kitchen.commands";
    public static final String DELIVERY_COMMANDS = "delivery.commands";
    public static final String ORDER_EVENTS = "order.events";
    public static final String KITCHEN_EVENTS = "kitchen.events";
    public static final String CATALOG_EVENTS = "catalog.events";

    private Messaging() {
    }
}
