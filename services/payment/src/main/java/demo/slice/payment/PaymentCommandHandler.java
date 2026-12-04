package demo.slice.payment;

import demo.slice.contracts.Command;
import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.Command.RefundPayment;
import demo.slice.contracts.Event.PaymentAuthorized;
import demo.slice.contracts.Event.PaymentDeclined;
import demo.slice.contracts.Event.PaymentRefunded;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.PaymentMethod;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.ProcessedMessages;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** A pretend payment provider: authorizes after a short "bank" delay, declines the declined test card. */
@Component
@RabbitListener(queues = Messaging.PAYMENT_COMMANDS, concurrency = "3")
public class PaymentCommandHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentCommandHandler.class);

    private final PaymentRepository payments;
    private final PizzaPublisher publisher;
    private final ProcessedMessages processed;
    private final TransactionTemplate tx;
    private final PaymentProperties properties;
    private final double speed;
    private final MeterRegistry metrics;
    private final Clock clock;

    PaymentCommandHandler(PaymentRepository payments, PizzaPublisher publisher, ProcessedMessages processed,
            TransactionTemplate tx, PaymentProperties properties, @Value("${slice.simulation.speed}") double speed,
            MeterRegistry metrics, Clock clock) {
        this.payments = payments;
        this.publisher = publisher;
        this.processed = processed;
        this.tx = tx;
        this.properties = properties;
        this.speed = speed;
        this.metrics = metrics;
        this.clock = clock;
    }

    @RabbitHandler
    public void on(Command command, @Header(AmqpHeaders.MESSAGE_ID) String messageId) throws InterruptedException {
        // The bank is slow; wait outside the DB transaction so no connection is held while "waiting".
        Thread.sleep((long) (properties.latency().toMillis() / speed));

        tx.executeWithoutResult(status -> {
            if (!processed.firstDelivery(messageId)) {
                log.info("Skipping duplicate {} {}", MessageTypes.typeOf(command), messageId);
                return;
            }
            switch (command) {
                case AuthorizePayment c -> authorize(c);
                case RefundPayment c -> refund(c);
                default -> log.warn("Unexpected command {}", MessageTypes.typeOf(command));
            }
        });
    }

    private void authorize(AuthorizePayment command) {
        if (payments.findByOrderId(command.orderId()).isPresent()) {
            log.info("Order {} already has a payment", command.orderId());
            return;
        }
        Instant now = Instant.now(clock);
        boolean declined = command.method() == PaymentMethod.CARD_DECLINED
                || ThreadLocalRandom.current().nextDouble() < properties.declineRate();
        if (declined) {
            payments.save(Payment.declined(command.orderId(), command.amountCents(), command.method(), "card_declined", now));
            publisher.publish(new PaymentDeclined(command.orderId(), "card_declined"));
            metrics.counter("pizza.payments", "outcome", "declined").increment();
            log.info("Declined {} cents for order {}", command.amountCents(), command.orderId());
        } else {
            var payment = payments.save(Payment.authorized(command.orderId(), command.amountCents(), command.method(), now));
            publisher.publish(new PaymentAuthorized(command.orderId(), payment.getId()));
            metrics.counter("pizza.payments", "outcome", "authorized").increment();
            log.info("Authorized {} cents for order {}", command.amountCents(), command.orderId());
        }
    }

    private void refund(RefundPayment command) {
        payments.findByOrderId(command.orderId())
                .filter(payment -> payment.refund(Instant.now(clock)))
                .ifPresentOrElse(
                        payment -> {
                            publisher.publish(new PaymentRefunded(command.orderId(), payment.getId()));
                            metrics.counter("pizza.payments", "outcome", "refunded").increment();
                            log.info("Refunded order {}", command.orderId());
                        },
                        () -> log.warn("Nothing to refund for order {}", command.orderId()));
    }
}
