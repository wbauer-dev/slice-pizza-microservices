package demo.slice.order;

import static demo.slice.contracts.Messaging.PAYMENT_COMMANDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.PaymentMethod;
import demo.slice.order.CatalogClient.CatalogPizza;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.json.JsonMapper;

/** The transactional outbox: atomic with the business change, and nothing lost while RabbitMQ is away. */
@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class OutboxTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4-management-alpine");

    @MockitoBean
    CatalogClient catalog;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    PizzaPublisher publisher;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    RabbitAdmin admin;

    @Autowired
    MessageConverter converter;

    @BeforeEach
    void setUp() {
        when(catalog.pizzas(anyList())).thenReturn(List.of(new CatalogPizza(
                "margherita", Map.of("de", "Margherita"), 950, List.of("tomato", "mozzarella"), true)));
        admin.purgeQueue(PAYMENT_COMMANDS);
    }

    @Test
    void rolledBackTransactionSendsNothing() {
        UUID orderId = UUID.randomUUID();

        tx.executeWithoutResult(status -> {
            publisher.publish(new AuthorizePayment(orderId, "anna", 950, PaymentMethod.CARD_OK));
            status.setRollbackOnly();
        });

        assertThat(outboxRows(orderId, false)).isZero();
        assertThat(rabbit.receive(PAYMENT_COMMANDS, 1500)).isNull();
    }

    @Test
    void committedMessageIsPublishedWithItsOutboxIdAndMarked() {
        UUID orderId = UUID.randomUUID();

        tx.executeWithoutResult(status -> publisher.publish(new AuthorizePayment(orderId, "anna", 950, PaymentMethod.CARD_OK)));

        Message message = rabbit.receive(PAYMENT_COMMANDS, 5000);
        assertThat(message).isNotNull();
        assertThat(converter.fromMessage(message)).isInstanceOfSatisfying(AuthorizePayment.class,
                command -> assertThat(command.orderId()).isEqualTo(orderId));
        String outboxId = jdbc.sql("select message_id from outbox_message where order_id = ?").param(orderId)
                .query(String.class).single();
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(outboxId);
        await().atMost(Duration.ofSeconds(5)).until(() -> outboxRows(orderId, true) == 1);
    }

    @Test
    void ordersAreAcceptedWhileRabbitMqIsDownAndSentWhenItIsBack() throws Exception {
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(rabbitmq.getContainerId()).exec();
        UUID orderId;
        try {
            var result = mvc.post().uri("/api/orders")
                    .with(jwt().jwt(j -> j.subject("anna-id").claim("name", "Anna"))
                            .authorities(new SimpleGrantedAuthority("ROLE_customer")))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"items": [{"pizzaId": "margherita", "quantity": 1}],
                             "address": {"label": "Graben 21", "lat": 48.2087, "lng": 16.3695},
                             "paymentMethod": "CARD_OK"}""")
                    .exchange();
            assertThat(result).hasStatus(HttpStatus.CREATED); // no broker needed to take an order
            String body = result.getMvcResult().getResponse().getContentAsString();
            orderId = UUID.fromString(JsonMapper.builder().build().readTree(body).get("id").asString());

            Thread.sleep(2000); // the relay tries, and cannot get through
            assertThat(outboxRows(orderId, false)).as("waiting in the outbox").isEqualTo(2);
        } finally {
            docker.unpauseContainerCmd(rabbitmq.getContainerId()).exec();
        }

        Message message = rabbit.receive(PAYMENT_COMMANDS, 30_000);
        assertThat(message).as("sent once RabbitMQ is back").isNotNull();
        assertThat(((AuthorizePayment) converter.fromMessage(message)).orderId()).isEqualTo(orderId);
        await().atMost(Duration.ofSeconds(30)).until(() -> outboxRows(orderId, false) == 0);
    }

    private long outboxRows(UUID orderId, boolean published) {
        return jdbc.sql("select count(*) from outbox_message where order_id = ? and (published_at is not null) = ?")
                .params(orderId, published).query(Long.class).single();
    }
}
