package demo.slice.order;

import static demo.slice.contracts.Messaging.DELIVERY_COMMANDS;
import static demo.slice.contracts.Messaging.KITCHEN_COMMANDS;
import static demo.slice.contracts.Messaging.PAYMENT_COMMANDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.Command.DispatchDelivery;
import demo.slice.contracts.Command.PrepareOrder;
import demo.slice.contracts.Command.RefundPayment;
import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.contracts.Event.KitchenReady;
import demo.slice.contracts.Event.KitchenRejected;
import demo.slice.contracts.Event.PaymentRefunded;
import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.Event.PaymentAuthorized;
import demo.slice.contracts.Event.PaymentDeclined;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.OrderStatus;
import demo.slice.order.CatalogClient.CatalogPizza;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import org.springframework.web.client.ResourceAccessException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Drives the saga through real RabbitMQ and Postgres. The test plays the participants: it reads the commands
 * the orchestrator sends and answers with events.
 */
@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class OrderSagaTests {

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
    RabbitTemplate rabbit;

    @Autowired
    RabbitAdmin admin;

    @Autowired
    PizzaPublisher publisher;

    @Autowired
    OrderRepository orders;

    @Autowired
    JdbcClient jdbc;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        when(catalog.pizzas(anyList())).thenReturn(List.of(new CatalogPizza(
                "margherita", Map.of("de", "Margherita", "en", "Margherita"), 950, List.of("tomato", "mozzarella", "basil"), true)));
        List.of(PAYMENT_COMMANDS, KITCHEN_COMMANDS, DELIVERY_COMMANDS).forEach(admin::purgeQueue);
    }

    @Test
    void happyPathFromOrderToDispatch() throws Exception {
        UUID orderId = placeOrder("anna-id", "CARD_OK");

        var authorize = receive(PAYMENT_COMMANDS, AuthorizePayment.class);
        assertThat(authorize.orderId()).isEqualTo(orderId);
        assertThat(authorize.amountCents()).isEqualTo(1900);

        publisher.publish(new PaymentAuthorized(orderId, UUID.randomUUID()));
        var prepare = receive(KITCHEN_COMMANDS, PrepareOrder.class);
        assertThat(prepare.items()).singleElement().satisfies(item -> {
            assertThat(item.pizzaId()).isEqualTo("margherita");
            assertThat(item.quantity()).isEqualTo(2);
        });

        publisher.publish(new KitchenStarted(orderId, 1));
        publisher.publish(new KitchenReady(orderId));
        var dispatch = receive(DELIVERY_COMMANDS, DispatchDelivery.class);
        assertThat(dispatch.customerName()).isEqualTo("Anna Demo");
        assertThat(dispatch.address().label()).isEqualTo("Graben 21");

        awaitStatus(orderId, OrderStatus.BAKED);
        assertThat(mvc.get().uri("/api/orders/" + orderId).with(customer("anna-id")))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.history.length()", n -> assertThat(n).asNumber().isEqualTo(4));
    }

    @Test
    void declinedPaymentCancelsTheOrder() throws Exception {
        UUID orderId = placeOrder("ben-id", "CARD_DECLINED");
        receive(PAYMENT_COMMANDS, AuthorizePayment.class);

        publisher.publish(new PaymentDeclined(orderId, "card_declined"));

        awaitStatus(orderId, OrderStatus.CANCELLED);
        assertThat(rabbit.receive(KITCHEN_COMMANDS, 1000)).as("no kitchen command").isNull();
    }

    @Test
    void kitchenRejectionIsCompensatedWithARefund() throws Exception {
        UUID orderId = placeOrder("anna-id", "CARD_OK");
        receive(PAYMENT_COMMANDS, AuthorizePayment.class);
        publisher.publish(new PaymentAuthorized(orderId, UUID.randomUUID()));
        receive(KITCHEN_COMMANDS, PrepareOrder.class);

        publisher.publish(new KitchenRejected(orderId, "missing_ingredients", List.of("mozzarella")));
        var refund = receive(PAYMENT_COMMANDS, RefundPayment.class);
        assertThat(refund.amountCents()).isEqualTo(1900);
        awaitStatus(orderId, OrderStatus.REFUND_PENDING);

        publisher.publish(new PaymentRefunded(orderId, UUID.randomUUID()));
        awaitStatus(orderId, OrderStatus.CANCELLED);
        assertThat(mvc.get().uri("/api/orders/" + orderId).with(customer("anna-id")))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.cancelReason", r -> assertThat(r).asString().isEqualTo("KITCHEN_REJECTED"))
                .hasPathSatisfying("$.missingIngredients", m -> assertThat(m).asArray().containsExactly("mozzarella"))
                .hasPathSatisfying("$.history[*].status", h -> assertThat(h).asArray()
                        .containsExactly("PAYMENT_PENDING", "PAID", "REFUND_PENDING", "CANCELLED"));
        assertThat(rabbit.receive(DELIVERY_COMMANDS, 500)).as("nothing to deliver").isNull();
    }

    @Test
    void eventsWithoutAnOrderAreIgnored() throws Exception {
        // routed here only if someone binds too broadly; must not break the consumer
        rabbit.convertAndSend(Messaging.EVENTS_EXCHANGE, "kitchen.accepted",
                new IngredientStockChanged("basil", false, Instant.now()));
        UUID orderId = placeOrder("anna-id", "CARD_OK");
        receive(PAYMENT_COMMANDS, AuthorizePayment.class);
        publisher.publish(new PaymentAuthorized(orderId, UUID.randomUUID()));
        awaitStatus(orderId, OrderStatus.PAID);
        assertThat(rabbit.receive(Messaging.ORDER_EVENTS + ".dlq", 500)).isNull();
    }

    @Test
    void redeliveredEventIsProcessedOnlyOnce() throws Exception {
        UUID orderId = placeOrder("anna-id", "CARD_OK");
        receive(PAYMENT_COMMANDS, AuthorizePayment.class);

        var event = new PaymentAuthorized(orderId, UUID.randomUUID());
        for (int i = 0; i < 2; i++) {
            rabbit.convertAndSend(Messaging.EVENTS_EXCHANGE, "payment.authorized", event, m -> {
                m.getMessageProperties().setMessageId("redelivery-" + orderId);
                return m;
            });
        }

        receive(KITCHEN_COMMANDS, PrepareOrder.class);
        assertThat(rabbit.receive(KITCHEN_COMMANDS, 1500)).as("second PrepareOrder").isNull();
        assertThat(jdbc.sql("select count(*) from processed_message where message_id = ?")
                .param("redelivery-" + orderId).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void catalogDownMeans503AndNoOrder() throws Exception {
        when(catalog.pizzas(anyList())).thenThrow(new ResourceAccessException("Connection refused"));
        long before = orders.count();

        assertThat(post("anna-id", "CARD_OK"))
                .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .bodyJson()
                .hasPathSatisfying("$.type", t -> assertThat(t).asString().isEqualTo("urn:slice:order:catalog-unavailable"));
        assertThat(orders.count()).isEqualTo(before);
    }

    @Test
    void customersOnlySeeTheirOwnOrders() throws Exception {
        UUID orderId = placeOrder("anna-id", "CARD_OK");

        assertThat(mvc.get().uri("/api/orders/" + orderId).with(customer("ben-id"))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/orders").with(customer("ben-id")))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$[*].id", ids -> assertThat(ids).asArray().doesNotContain(orderId.toString()));
    }

    @Test
    void invalidRequestIsRejected() throws Exception {
        assertThat(mvc.post().uri("/api/orders").with(customer("anna-id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[],\"paymentMethod\":\"CARD_OK\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    // ------------------------------------------------------------------ helpers

    private UUID placeOrder(String customerId, String paymentMethod) throws java.io.UnsupportedEncodingException {
        var result = post(customerId, paymentMethod);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        String body = result.getMvcResult().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(body).get("id").asString());
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult post(String customerId, String paymentMethod) {
        return mvc.post().uri("/api/orders").with(customer(customerId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items": [{"pizzaId": "margherita", "quantity": 1}, {"pizzaId": "margherita", "quantity": 1}],
                         "address": {"label": "Graben 21", "lat": 48.2087, "lng": 16.3695},
                         "paymentMethod": "%s"}
                        """.formatted(paymentMethod))
                .exchange();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor customer(String subject) {
        return jwt().jwt(j -> j.subject(subject).claim("name", "Anna Demo"))
                .authorities(new SimpleGrantedAuthority("ROLE_customer"));
    }

    private <T> T receive(String queue, Class<T> type) {
        Object message = rabbit.receiveAndConvert(queue, 5000);
        assertThat(message).as("message on %s", queue).isInstanceOf(type);
        return type.cast(message);
    }

    private void awaitStatus(UUID orderId, OrderStatus status) {
        await().atMost(Duration.ofSeconds(5))
                .until(() -> orders.findById(orderId).map(Order::getStatus).orElse(null) == status);
    }
}
