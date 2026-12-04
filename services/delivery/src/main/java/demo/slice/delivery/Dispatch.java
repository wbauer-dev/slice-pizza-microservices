package demo.slice.delivery;

import demo.slice.contracts.Command;
import demo.slice.contracts.Command.DispatchDelivery;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.ProcessedMessages;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Takes dispatch commands from the order service and drives the courier simulation (single instance assumed). */
@Component
public class Dispatch implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(Dispatch.class);

    private final CourierRepository couriers;
    private final DeliveryRepository deliveries;
    private final PizzaPublisher publisher;
    private final ProcessedMessages processed;
    private final DeliveryProperties properties;
    private final Dispatcher.Settings settings;
    private final Clock clock;

    Dispatch(CourierRepository couriers, DeliveryRepository deliveries, PizzaPublisher publisher,
            ProcessedMessages processed, DeliveryProperties properties,
            @Value("${slice.simulation.speed}") double speed, Clock clock) {
        this.couriers = couriers;
        this.deliveries = deliveries;
        this.publisher = publisher;
        this.processed = processed;
        this.properties = properties;
        this.settings = new Dispatcher.Settings(properties.pizzeria().location(),
                properties.speedKmh() / 3.6 * properties.timeLapse() * speed,
                properties.handover().dividedBy(Math.max(1, Math.round(speed))));
        this.clock = clock;
    }

    /** Makes sure the configured number of couriers exists, waiting at the pizzeria. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (int i = 1; i <= properties.couriers(); i++) {
            String id = "c" + i;
            if (!couriers.existsById(id)) {
                String name = properties.names().get((i - 1) % properties.names().size());
                couriers.save(new Courier(id, name, properties.pizzeria().location()));
                log.info("Courier {} ({}) is ready", id, name);
            }
        }
    }

    @RabbitListener(queues = Messaging.DELIVERY_COMMANDS)
    @Transactional
    public void onCommand(Command command, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        if (!processed.firstDelivery(messageId)) {
            return;
        }
        if (!(command instanceof DispatchDelivery dispatch)) {
            log.warn("Unexpected command {}", MessageTypes.typeOf(command));
            return;
        }
        if (deliveries.existsByOrderId(dispatch.orderId())) {
            return;
        }
        var a = dispatch.address();
        deliveries.save(new Delivery(dispatch.orderId(), dispatch.customerId(), dispatch.customerName(), a.label(),
                new GeoPoint(a.lat(), a.lng()), Instant.now(clock)));
        log.info("Delivery for order {} to '{}' is waiting for a courier", dispatch.orderId(), a.label());
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void tick() {
        var events = Dispatcher.tick(settings,
                couriers.findAllByOrderByIdAsc(),
                deliveries.findByStatusOrderByCreatedAtAsc(Delivery.Status.WAITING),
                id -> deliveries.findById(id).orElseThrow(),
                Instant.now(clock));
        events.forEach(publisher::publish);
    }
}
