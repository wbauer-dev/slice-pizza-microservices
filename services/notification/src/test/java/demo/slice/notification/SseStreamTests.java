package demo.slice.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.Event.OrderStatusChanged;
import demo.slice.contracts.OrderStatus;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import reactor.test.StepVerifier;

/** RabbitMQ event in, Server-Sent Event out – only to the right browser. */
@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureWebTestClient(timeout = "10s")
@Testcontainers
class SseStreamTests {

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4-management-alpine");

    @Autowired
    WebTestClient client;

    @Autowired
    PizzaPublisher publisher;

    private static final ParameterizedTypeReference<ServerSentEvent<String>> SSE = new ParameterizedTypeReference<>() { };

    @Test
    void customerReceivesOnlyOwnOrderUpdates() {
        UUID orderId = UUID.randomUUID();
        var stream = client.mutateWith(mockJwt().jwt(j -> j.subject("anna")))
                .get().uri("/sse/me").accept(MediaType.TEXT_EVENT_STREAM)
                .exchange().expectStatus().isOk()
                .returnResult(SSE).getResponseBody();

        StepVerifier.create(stream.filter(e -> e.event() != null))
                .assertNext(hello -> assertThat(hello.event()).isEqualTo("hello"))
                .then(() -> {
                    publisher.publish(new KitchenStarted(orderId, 1)); // internal, must not arrive
                    publisher.publish(new OrderStatusChanged(UUID.randomUUID(), "ben", OrderStatus.PAID, null, null, Instant.now()));
                    publisher.publish(new OrderStatusChanged(orderId, "anna", OrderStatus.PAID, OrderStatus.PAYMENT_PENDING, null, Instant.now()));
                })
                .assertNext(e -> {
                    assertThat(e.event()).isEqualTo("order.status-changed");
                    assertThat(e.data()).contains(orderId.toString()).contains("\"PAID\"");
                })
                .thenCancel()
                .verify(Duration.ofSeconds(10));
    }

    @Test
    void kitchenStreamNeedsKitchenRole() {
        client.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_customer")))
                .get().uri("/sse/kitchen").exchange().expectStatus().isForbidden();
        client.get().uri("/sse/me").exchange().expectStatus().isUnauthorized();
    }
}
