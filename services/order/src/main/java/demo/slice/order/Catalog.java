package demo.slice.order;

import demo.slice.order.CatalogClient.CatalogPizza;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.web.service.registry.ImportHttpServices;

/**
 * The only synchronous call between services: order → catalog for validation and the price snapshot.
 * Guarded by timeouts (application.yml) and a circuit breaker, so a dead catalog makes new orders fail fast
 * with 503 while orders already in flight are not affected.
 */
@Component
class Catalog {

    private final CatalogClient client;
    private final CircuitBreaker circuitBreaker;

    Catalog(CatalogClient client, CircuitBreakerFactory<?, ?> circuitBreakers) {
        this.client = client;
        this.circuitBreaker = circuitBreakers.create("catalog");
    }

    Map<String, CatalogPizza> pizzas(Collection<String> ids) {
        List<CatalogPizza> pizzas = circuitBreaker.run(
                () -> client.pizzas(List.copyOf(ids)),
                failure -> {
                    throw OrderProblems.catalogUnavailable(failure);
                });
        return pizzas.stream().collect(Collectors.toMap(CatalogPizza::id, Function.identity()));
    }

    @Configuration(proxyBeanMethods = false)
    @ImportHttpServices(group = "catalog", types = CatalogClient.class)
    static class ClientConfiguration {
    }
}
