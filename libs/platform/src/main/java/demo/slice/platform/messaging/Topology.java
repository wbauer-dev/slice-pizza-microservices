package demo.slice.platform.messaging;

import static demo.slice.contracts.Messaging.CATALOG_EVENTS;
import static demo.slice.contracts.Messaging.COMMANDS_EXCHANGE;
import static demo.slice.contracts.Messaging.DEAD_LETTER_EXCHANGE;
import static demo.slice.contracts.Messaging.DELIVERY_COMMANDS;
import static demo.slice.contracts.Messaging.EVENTS_EXCHANGE;
import static demo.slice.contracts.Messaging.KITCHEN_COMMANDS;
import static demo.slice.contracts.Messaging.KITCHEN_EVENTS;
import static demo.slice.contracts.Messaging.ORDER_EVENTS;
import static demo.slice.contracts.Messaging.PAYMENT_COMMANDS;

import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

/**
 * The canonical queue declarations. Consumers declare the queues they read; the order service also
 * declares the command queues it writes to, so commands wait in RabbitMQ while a participant is down
 * (or not deployed yet). Both sides use these factories, so the arguments always match.
 */
public final class Topology {

    private Topology() {
    }

    public static Declarables paymentCommands() {
        return workQueue(PAYMENT_COMMANDS, COMMANDS_EXCHANGE, "payment.*");
    }

    public static Declarables kitchenCommands() {
        return workQueue(KITCHEN_COMMANDS, COMMANDS_EXCHANGE, "kitchen.*");
    }

    public static Declarables deliveryCommands() {
        return workQueue(DELIVERY_COMMANDS, COMMANDS_EXCHANGE, "delivery.*");
    }

    public static Declarables orderEvents() {
        return workQueue(ORDER_EVENTS, EVENTS_EXCHANGE,
                "payment.*", "kitchen.*", "delivery.assigned", "delivery.picked-up", "delivery.delivered");
    }

    public static Declarables kitchenEvents() {
        return workQueue(KITCHEN_EVENTS, EVENTS_EXCHANGE, "delivery.picked-up");
    }

    public static Declarables catalogEvents() {
        return workQueue(CATALOG_EVENTS, EVENTS_EXCHANGE, "kitchen.stock.changed");
    }

    /**
     * A durable work queue with its own dead-letter queue: a message that still fails after the listener's
     * retries is rejected and lands in {@code <queue>.dlq}.
     */
    public static Declarables workQueue(String queue, String exchange, String... routingKeys) {
        Queue main = QueueBuilder.durable(queue)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(queue)
                .build();
        Queue deadLetters = QueueBuilder.durable(queue + ".dlq").build();

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(main);
        declarables.add(deadLetters);
        declarables.add(new Binding(deadLetters.getName(), Binding.DestinationType.QUEUE, DEAD_LETTER_EXCHANGE, queue, null));
        for (String key : routingKeys) {
            declarables.add(new Binding(queue, Binding.DestinationType.QUEUE, exchange, key, null));
        }
        return new Declarables(declarables);
    }
}
