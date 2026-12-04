package demo.slice.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import demo.slice.contracts.Command.PrepareOrder;
import demo.slice.contracts.Event.KitchenAccepted;
import demo.slice.contracts.Event.KitchenReady;
import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.Messaging;
import demo.slice.contracts.OrderItem;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.Topology;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = {
        "slice.kitchen.bake-time=1s",
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class KitchenTests {

    static final String PROBE = "test.kitchen-events";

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

    @Autowired
    MockMvcTester mvc;

    @BeforeEach
    void listenToKitchenEvents() {
        Topology.workQueue(PROBE, Messaging.EVENTS_EXCHANGE, "kitchen.*").getDeclarables().forEach(d -> {
            if (d instanceof Queue q) admin.declareQueue(q);
            if (d instanceof Binding b) admin.declareBinding(b);
        });
        admin.purgeQueue(PROBE);
    }

    @Test
    void orderGoesThroughTheOven() {
        UUID orderId = UUID.randomUUID();
        publisher.publish(new PrepareOrder(orderId,
                List.of(new OrderItem("diavola", Map.of("de", "Diavola", "en", "Diavola"), List.of("tomato", "chili"), 1))));

        assertThat(receive()).isInstanceOf(KitchenAccepted.class);
        assertThat(receive()).isInstanceOfSatisfying(KitchenStarted.class, e -> assertThat(e.oven()).isEqualTo(1));
        assertThat(receive()).isInstanceOfSatisfying(KitchenReady.class, e -> assertThat(e.orderId()).isEqualTo(orderId));

        assertThat(mvc.get().uri("/api/kitchen/tickets").with(staff("ROLE_kitchen")))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.ovens", n -> assertThat(n).asNumber().isEqualTo(3))
                .hasPathSatisfying("$.tickets[?(@.orderId == '" + orderId + "')].status",
                        s -> assertThat(s).asArray().containsExactly("READY"));
    }

    @Test
    void boardIsForKitchenStaffOnly() {
        assertThat(mvc.get().uri("/api/kitchen/tickets").with(staff("ROLE_customer"))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/kitchen/tickets")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private Object receive() {
        return rabbit.receiveAndConvert(PROBE, 5000);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor staff(String role) {
        return jwt().authorities(new SimpleGrantedAuthority(role));
    }
}
