package demo.slice.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class MenuControllerTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4-management-alpine");

    @Autowired
    PizzaPublisher publisher;

    @Autowired
    MockMvcTester mvc;

    @Test
    void menuIsPublicAndBilingual() {
        assertThat(mvc.get().uri("/api/menu"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.length()", len -> assertThat(len).asNumber().isEqualTo(12))
                .hasPathSatisfying("$[0].id", id -> assertThat(id).asString().isEqualTo("margherita"))
                .hasPathSatisfying("$[0].name.de", n -> assertThat(n).asString().isEqualTo("Margherita"))
                .hasPathSatisfying("$[0].toppings", t -> assertThat(t).asArray().contains("tomato", "mozzarella", "basil"));
    }

    @Test
    void menuCanBeFilteredByIds() {
        assertThat(mvc.get().uri("/api/menu?ids=diavola,tonno"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$[*].id", ids -> assertThat(ids).asArray().containsExactly("diavola", "tonno"));
    }

    @Test
    void unknownPizzaIsAProblemDetail() {
        assertThat(mvc.get().uri("/api/menu/calzone-deluxe"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .hasPathSatisfying("$.type", t -> assertThat(t).asString().isEqualTo("urn:slice:catalog:pizza-not-found"));
    }

    @Test
    void everythingElseNeedsAToken() {
        assertThat(mvc.post().uri("/api/menu")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void kitchenStockChangesTheMenu() {
        Instant t0 = Instant.now();
        publisher.publish(new IngredientStockChanged("gorgonzola", false, t0));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(mvc.get().uri("/api/menu/quattro-formaggi")).hasStatusOk().bodyJson()
                        .hasPathSatisfying("$.available", a -> assertThat(a).asBoolean().isFalse())
                        .hasPathSatisfying("$.missingIngredients", m -> assertThat(m).asArray().containsExactly("gorgonzola")));
        assertThat(mvc.get().uri("/api/menu/margherita")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.available", a -> assertThat(a).asBoolean().isTrue());

        // an older event arriving late must not undo the newer state
        publisher.publish(new IngredientStockChanged("gorgonzola", true, t0.minusSeconds(60)));
        publisher.publish(new IngredientStockChanged("gorgonzola", true, t0.plusSeconds(1)));
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(mvc.get().uri("/api/menu/quattro-formaggi")).hasStatusOk().bodyJson()
                        .hasPathSatisfying("$.available", a -> assertThat(a).asBoolean().isTrue()));
    }
}
