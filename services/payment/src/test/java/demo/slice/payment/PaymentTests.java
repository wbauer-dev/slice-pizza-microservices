package demo.slice.payment;

import static org.assertj.core.api.Assertions.assertThat;

import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.Command.RefundPayment;
import demo.slice.contracts.Event.PaymentAuthorized;
import demo.slice.contracts.Event.PaymentDeclined;
import demo.slice.contracts.Event.PaymentRefunded;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.PaymentMethod;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.Topology;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = {
        "slice.payment.latency=10ms",
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@Testcontainers
class PaymentTests {

    static final String PROBE = "test.payment-events";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4-management-alpine");

    @Autowired
    PizzaPublisher publisher;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    RabbitAdmin admin;

    @BeforeEach
    void listenToPaymentEvents() {
        Topology.workQueue(PROBE, Messaging.EVENTS_EXCHANGE, "payment.*").getDeclarables().forEach(d -> {
            switch (d) {
                case org.springframework.amqp.core.Queue q -> admin.declareQueue(q);
                case org.springframework.amqp.core.Binding b -> admin.declareBinding(b);
                default -> { }
            }
        });
        admin.purgeQueue(PROBE);
    }

    @Test
    void okCardIsAuthorizedAndCanBeRefunded() {
        UUID orderId = UUID.randomUUID();
        publisher.publish(new AuthorizePayment(orderId, "anna", 1900, PaymentMethod.CARD_OK));
        var authorized = receive(PaymentAuthorized.class);
        assertThat(authorized.orderId()).isEqualTo(orderId);

        publisher.publish(new RefundPayment(orderId, 1900));
        var refunded = receive(PaymentRefunded.class);
        assertThat(refunded.paymentId()).isEqualTo(authorized.paymentId());
    }

    @Test
    void declinedTestCardIsDeclined() {
        UUID orderId = UUID.randomUUID();
        publisher.publish(new AuthorizePayment(orderId, "ben", 950, PaymentMethod.CARD_DECLINED));

        assertThat(receive(PaymentDeclined.class).reason()).isEqualTo("card_declined");
    }

    @Test
    void secondAuthorizationForTheSameOrderIsIgnored() {
        UUID orderId = UUID.randomUUID();
        publisher.publish(new AuthorizePayment(orderId, "anna", 950, PaymentMethod.CARD_OK));
        publisher.publish(new AuthorizePayment(orderId, "anna", 950, PaymentMethod.CARD_OK));

        receive(PaymentAuthorized.class);
        assertThat(rabbit.receive(PROBE, 1500)).isNull();
    }

    private <T> T receive(Class<T> type) {
        Object message = rabbit.receiveAndConvert(PROBE, 5000);
        assertThat(message).isInstanceOf(type);
        return type.cast(message);
    }
}
