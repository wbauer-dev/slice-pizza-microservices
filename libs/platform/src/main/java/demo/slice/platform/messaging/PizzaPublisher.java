package demo.slice.platform.messaging;

import demo.slice.contracts.Command;
import demo.slice.contracts.Event;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.PizzaMessage;
import demo.slice.platform.outbox.OutboxRelay;
import demo.slice.platform.outbox.OutboxStore;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.Date;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sends commands and events.
 *
 * <p>With a database (order, payment, kitchen, delivery) every message goes through the <b>transactional
 * outbox</b>: it is written in the same transaction as the business change and published by the
 * {@link OutboxRelay}. Nothing is sent for a rolled-back transaction, and nothing gets lost when RabbitMQ is
 * down after the commit. Courier positions skip the outbox on purpose: they are transient, and the next one
 * follows within a second.
 *
 * <p>Without an outbox, a message is sent directly (inside a transaction only after the commit).
 *
 * <p>Every send runs in its own observation {@code pizza.publish}, tagged with the message type and the order
 * id. Tempo can then find every trace an order was part of ({@code {span.order.id="…"}}), including the ones
 * started by schedulers, and the metrics count messages per type.
 *
 */
public class PizzaPublisher {

    private static final Logger log = LoggerFactory.getLogger(PizzaPublisher.class);

    private final RabbitTemplate rabbit;
    private final String appId;
    private final ObservationRegistry observations;
    private final OutboxStore outbox;

    /** @param outbox {@code null} to send directly */
    public PizzaPublisher(RabbitTemplate rabbit, String appId, ObservationRegistry observations, OutboxStore outbox) {
        this.rabbit = rabbit;
        this.appId = appId;
        this.observations = observations;
        this.outbox = outbox;
    }

    public void publish(PizzaMessage message) {
        if (outbox != null && !(message instanceof Event.DeliveryPosition)) {
            String type = MessageTypes.typeOf(message);
            observe(type, message, () -> outbox.save(message, exchangeFor(message), type));
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(message);
                }
            });
        } else {
            send(message);
        }
    }

    private void send(PizzaMessage message) {
        String type = MessageTypes.typeOf(message);
        observe(type, message, () -> convertAndSend(type, message));
    }

    /** One span per message, tagged with type and order id (also when it only goes into the outbox). */
    private void observe(String type, PizzaMessage message, Runnable action) {
        Observation.createNotStarted("pizza.publish", observations)
                .contextualName("publish " + type)
                .lowCardinalityKeyValue("message.type", type)
                .highCardinalityKeyValue("order.id", message.orderId() == null ? "none" : message.orderId().toString())
                .observe(action);
    }

    private static String exchangeFor(PizzaMessage message) {
        return message instanceof Command ? Messaging.COMMANDS_EXCHANGE : Messaging.EVENTS_EXCHANGE;
    }

    private void convertAndSend(String type, PizzaMessage message) {
        rabbit.convertAndSend(exchangeFor(message), type, message, amqpMessage -> {
            var properties = amqpMessage.getMessageProperties();
            properties.setType(type);
            properties.setAppId(appId);
            properties.setTimestamp(new Date());
            if (message.orderId() != null) {
                properties.setCorrelationId(message.orderId().toString());
            }
            if (message instanceof Event.DeliveryPosition) {
                // High-frequency and only interesting right now: not persisted, expires quickly.
                properties.setDeliveryMode(MessageDeliveryMode.NON_PERSISTENT);
                properties.setExpiration("5000");
            }
            return amqpMessage;
        });
        log.debug("Published {} for order {}", type, message.orderId());
    }
}
