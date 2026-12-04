package demo.slice.kitchen;

import demo.slice.contracts.Command;
import demo.slice.contracts.Command.PrepareOrder;
import demo.slice.contracts.Event;
import demo.slice.contracts.Event.DeliveryPickedUp;
import demo.slice.contracts.Event.KitchenAccepted;
import demo.slice.contracts.Event.KitchenRejected;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.OrderItem;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.ProcessedMessages;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class Kitchen {

    private static final Logger log = LoggerFactory.getLogger(Kitchen.class);

    private final TicketRepository tickets;
    private final PizzaPublisher publisher;
    private final ProcessedMessages processed;
    private final Stock stock;
    private final KitchenProperties properties;
    private final double speed;
    private final Clock clock;

    Kitchen(TicketRepository tickets, PizzaPublisher publisher, ProcessedMessages processed, Stock stock,
            KitchenProperties properties, @Value("${slice.simulation.speed}") double speed, Clock clock) {
        this.tickets = tickets;
        this.publisher = publisher;
        this.processed = processed;
        this.stock = stock;
        this.properties = properties;
        this.speed = speed;
        this.clock = clock;
    }

    @RabbitListener(queues = Messaging.KITCHEN_COMMANDS)
    @Transactional
    public void onCommand(Command command, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        if (!processed.firstDelivery(messageId)) {
            return;
        }
        if (!(command instanceof PrepareOrder prepare)) {
            log.warn("Unexpected command {}", MessageTypes.typeOf(command));
            return;
        }
        if (tickets.existsByOrderId(prepare.orderId())) {
            return;
        }
        Instant now = Instant.now(clock);
        var ticket = Ticket.queue(prepare.orderId(), prepare.items(), bakeTime(prepare.items()), now);
        var missing = stock.missing(prepare.items());
        if (!missing.isEmpty()) {
            ticket.reject(missing, now);
            tickets.save(ticket);
            publisher.publish(new KitchenRejected(prepare.orderId(), "missing_ingredients", missing));
            log.info("Rejected order {}: missing {}", prepare.orderId(), missing);
            return;
        }
        tickets.save(ticket);
        publisher.publish(new KitchenAccepted(prepare.orderId(), ticket.getId()));
        log.info("Ticket {} queued for order {}", ticket.getId(), prepare.orderId());
    }

    @RabbitListener(queues = Messaging.KITCHEN_EVENTS)
    @Transactional
    public void onEvent(Event event, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        if (event instanceof DeliveryPickedUp pickedUp && processed.firstDelivery(messageId)) {
            tickets.findByOrderId(pickedUp.orderId()).ifPresent(ticket -> ticket.pickUp(Instant.now(clock)));
        }
    }

    /** Single kitchen instance assumed: the scheduler owns the ovens. */
    @Scheduled(fixedDelay = 500)
    @Transactional
    public void tick() {
        var events = Ovens.tick(properties.ovens(),
                tickets.findByStatusOrderByReceivedAtAsc(Ticket.Status.BAKING),
                tickets.findByStatusOrderByReceivedAtAsc(Ticket.Status.QUEUED),
                ticket -> stock.missing(ticket.getItems()),
                Instant.now(clock));
        events.forEach(event -> {
            publisher.publish(event);
            log.info("{} for order {}", MessageTypes.typeOf(event), event.orderId());
        });
    }

    Duration bakeTime(List<OrderItem> items) {
        int pizzas = items.stream().mapToInt(OrderItem::quantity).sum();
        Duration real = properties.bakeTime().plus(properties.perExtraPizza().multipliedBy(Math.max(0, pizzas - 1)));
        return Duration.ofMillis(Math.max(1000, (long) (real.toMillis() / speed)));
    }
}
