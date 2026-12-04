package demo.slice.order;

import demo.slice.contracts.CancelReason;
import demo.slice.contracts.Command.DispatchDelivery;
import demo.slice.contracts.Command.PrepareOrder;
import demo.slice.contracts.Command.RefundPayment;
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
import demo.slice.contracts.Messaging;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.OrderStatus;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.ProcessedMessages;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The saga orchestrator: reacts to participant events, moves the order through its state machine and
 * sends the next command. Every state change is announced as order.status-changed.
 */
@Component
@RabbitListener(queues = Messaging.ORDER_EVENTS)
public class OrderSaga {

    private static final Logger log = LoggerFactory.getLogger(OrderSaga.class);

    private final OrderRepository orders;
    private final PizzaPublisher publisher;
    private final ProcessedMessages processed;
    private final OrderMetrics metrics;
    private final Clock clock;

    OrderSaga(OrderRepository orders, PizzaPublisher publisher, ProcessedMessages processed, OrderMetrics metrics, Clock clock) {
        this.orders = orders;
        this.publisher = publisher;
        this.processed = processed;
        this.metrics = metrics;
        this.clock = clock;
    }

    @RabbitHandler
    @Transactional
    public void on(Event event, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        if (!processed.firstDelivery(messageId)) {
            log.info("Skipping duplicate {} {}", MessageTypes.typeOf(event), messageId);
            return;
        }
        if (event.orderId() == null) {
            return; // not about an order (e.g. stock changes, couriers driving back)
        }
        var order = orders.findById(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("{} for unknown order {}", MessageTypes.typeOf(event), event.orderId());
            return;
        }
        Instant now = Instant.now(clock);

        OrderStatusChanged changed = switch (event) {
            case PaymentAuthorized e -> then(order.moveTo(OrderStatus.PAID, now),
                    () -> publisher.publish(new PrepareOrder(order.getId(), order.kitchenItems())));
            case PaymentDeclined e -> order.cancel(CancelReason.PAYMENT_DECLINED, now);
            case KitchenRejected e -> then(order.kitchenRejected(e.missingIngredients(), now),
                    () -> publisher.publish(new RefundPayment(order.getId(), order.getTotalCents())));
            case PaymentRefunded e -> order.moveTo(OrderStatus.CANCELLED, now);
            case KitchenStarted e -> order.moveTo(OrderStatus.PREPARING, now);
            case KitchenReady e -> then(order.moveTo(OrderStatus.BAKED, now),
                    () -> publisher.publish(new DispatchDelivery(order.getId(), order.getCustomerId(),
                            order.getCustomerName(), order.address())));
            case DeliveryAssigned e -> {
                order.assignCourier(e.courierName());
                yield null;
            }
            case DeliveryPickedUp e -> order.moveTo(OrderStatus.OUT_FOR_DELIVERY, now);
            case DeliveryDelivered e -> order.moveTo(OrderStatus.DELIVERED, now);
            case KitchenAccepted e -> null; // informational: the ticket is queued
            case IngredientStockChanged e -> null; // for the catalog, not routed to this queue
            case DeliveryPosition e -> null; // not routed to this queue
            case OrderStatusChanged e -> null; // our own event, not routed to this queue
        };

        if (changed != null) {
            publisher.publish(changed);
            metrics.count(changed);
            log.info("Order {} {} → {}", order.getId(), changed.previousStatus(), changed.status());
        } else {
            log.debug("{} did not change order {} ({})", MessageTypes.typeOf(event), order.getId(), order.getStatus());
        }
    }

    /** Runs the follow-up command only when the transition actually happened. */
    private static OrderStatusChanged then(OrderStatusChanged changed, Runnable followUp) {
        if (changed != null) {
            followUp.run();
        }
        return changed;
    }
}
