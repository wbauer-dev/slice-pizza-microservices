package demo.slice.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import demo.slice.contracts.Address;
import demo.slice.contracts.Command.DispatchDelivery;
import demo.slice.contracts.Event.DeliveryAssigned;
import demo.slice.contracts.Event.DeliveryDelivered;
import demo.slice.contracts.Event.DeliveryPickedUp;
import demo.slice.contracts.Messaging;
import demo.slice.platform.messaging.PizzaPublisher;
import demo.slice.platform.messaging.Topology;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = {
        "slice.delivery.time-lapse=500", // a 2 km ride takes well under a second
        "slice.delivery.handover=100ms",
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Import(DeliveryTests.Containers.class)
class DeliveryTests {

    static final String PROBE = "test.delivery-events";

    /** Containers as beans: stopped after the context, i.e. after the scheduler. */
    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }

        @Bean
        @ServiceConnection
        RabbitMQContainer rabbitmq() {
            return new RabbitMQContainer("rabbitmq:4.4-management-alpine");
        }
    }

    @Autowired
    PizzaPublisher publisher;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    RabbitAdmin admin;

    @Autowired
    MockMvcTester mvc;

    @BeforeEach
    void listen() {
        Topology.workQueue(PROBE, Messaging.EVENTS_EXCHANGE, "delivery.assigned", "delivery.picked-up", "delivery.delivered")
                .getDeclarables().forEach(d -> {
                    if (d instanceof Queue q) admin.declareQueue(q);
                    if (d instanceof Binding b) admin.declareBinding(b);
                });
        admin.purgeQueue(PROBE);
    }

    @Test
    void dispatchedOrderIsDelivered() {
        UUID orderId = UUID.randomUUID();
        publisher.publish(new DispatchDelivery(orderId, "anna", "Anna Demo", new Address("Praterstraße 40", 48.2155, 16.3858)));

        List<Object> events = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            events.add(rabbit.receiveAndConvert(PROBE, 10_000));
        }
        assertThat(events).hasExactlyElementsOfTypes(DeliveryAssigned.class, DeliveryPickedUp.class, DeliveryDelivered.class);
        assertThat(((DeliveryAssigned) events.getFirst()).courierName()).isEqualTo("Luca");

        assertThat(mvc.get().uri("/api/delivery/orders/" + orderId).with(jwt().jwt(j -> j.subject("anna"))))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.status", s -> assertThat(s).asString().isEqualTo("DELIVERED"));
        assertThat(mvc.get().uri("/api/delivery/orders/" + orderId).with(jwt().jwt(j -> j.subject("ben"))))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void pizzeriaIsPublicCouriersAreForStaff() {
        assertThat(mvc.get().uri("/api/delivery/pizzeria")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.lat", lat -> assertThat(lat).asNumber().isEqualTo(48.2082));
        assertThat(mvc.get().uri("/api/delivery/couriers").with(jwt())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/delivery/couriers")
                .with(jwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_kitchen"))))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.length()", n -> assertThat(n).asNumber().isEqualTo(3));
    }
}
