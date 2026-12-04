package demo.slice.gateway;

import java.net.URI;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Backend of the ops panel (admin only, see SecurityConfig): health of every service and the state of the
 * RabbitMQ queues. The gateway already knows all services, and the RabbitMQ credentials stay on the server.
 */
@RestController
@RequestMapping("/api/ops")
class OpsController {

    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(2);

    private final WebClient web;
    private final OpsProperties properties;

    OpsController(WebClient.Builder builder, OpsProperties properties) {
        this.web = builder.build();
        this.properties = properties;
    }

    @GetMapping("/health")
    Flux<ServiceHealth> health() {
        Flux<ServiceHealth> services = Flux.fromIterable(properties.health().entrySet())
                .flatMapSequential(service -> probe(service.getKey(), web.get().uri(service.getValue()))
                        .zipWith(outboxPending(service.getValue()), ServiceHealth::withOutbox));
        Mono<ServiceHealth> rabbitmq = probe("rabbitmq", rabbit().get().uri(management("/api/health/checks/alarms")));
        return services.concatWith(rabbitmq);
    }

    @GetMapping("/queues")
    Flux<QueueView> queues() {
        return rabbit().get()
                .uri(management("/api/queues/%2F?columns=name,messages,messages_ready,messages_unacknowledged,consumers,"
                        + "exclusive,message_stats.publish_details.rate,message_stats.deliver_get_details.rate"))
                .retrieve()
                .bodyToFlux(JsonNode.class)
                .map(QueueView::of)
                .sort((a, b) -> a.name().compareTo(b.name()));
    }

    /** Only dead-letter queues may be emptied from the panel. */
    @PostMapping("/queues/{name}/purge")
    Mono<ResponseEntity<Object>> purge(@PathVariable String name) {
        if (!name.endsWith(".dlq") || !name.matches("[a-z.\\-]+")) {
            var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Only *.dlq queues can be purged here");
            problem.setType(URI.create("urn:slice:gateway:not-a-dead-letter-queue"));
            return Mono.just(ResponseEntity.badRequest().body(problem));
        }
        return rabbit().delete().uri(management("/api/queues/%2F/" + name + "/contents"))
                .retrieve().toBodilessEntity()
                .map(response -> ResponseEntity.noContent().build());
    }

    private WebClient rabbit() {
        var rabbitmq = properties.rabbitmq();
        return web.mutate().defaultHeaders(h -> h.setBasicAuth(rabbitmq.username(), rabbitmq.password())).build();
    }

    /** A java.net.URI, so the "%2F" (default vhost) is not encoded a second time. */
    private URI management(String pathAndQuery) {
        return URI.create(properties.rabbitmq().url() + pathAndQuery);
    }

    /**
     * Messages waiting in the service's transactional outbox ({@code /actuator/health/outbox}, next to the
     * readiness URL); -1 for services without an outbox or when unreachable.
     */
    private Mono<Long> outboxPending(URI readinessUrl) {
        URI outboxUrl = URI.create(readinessUrl.toString().replace("/actuator/health/readiness", "/actuator/health/outbox"));
        if (outboxUrl.equals(readinessUrl)) {
            return Mono.just(-1L);
        }
        return web.get().uri(outboxUrl).retrieve().bodyToMono(JsonNode.class)
                .timeout(PROBE_TIMEOUT)
                .map(health -> health.path("details").path("pending").asLong(-1))
                .onErrorReturn(-1L);
    }

    private static Mono<ServiceHealth> probe(String name, WebClient.RequestHeadersSpec<?> request) {
        long start = System.nanoTime();
        return request.retrieve().toBodilessEntity()
                .timeout(PROBE_TIMEOUT)
                .map(response -> new ServiceHealth(name, "UP", elapsedMillis(start), null))
                .onErrorResume(e -> Mono.just(new ServiceHealth(name, "DOWN", elapsedMillis(start), null)));
    }

    private static long elapsedMillis(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    /** @param outboxPending messages waiting in the transactional outbox; null if the service has none */
    record ServiceHealth(String name, String status, long millis, Long outboxPending) {

        ServiceHealth withOutbox(Long pending) {
            return new ServiceHealth(name, status, millis, pending == null || pending < 0 ? null : pending);
        }
    }

    record QueueView(String name, long messages, long ready, long unacked, int consumers, boolean exclusive,
            double publishRate, double deliverRate, boolean deadLetter) {

        static QueueView of(JsonNode q) {
            JsonNode stats = q.path("message_stats");
            String name = q.path("name").asString();
            return new QueueView(name, q.path("messages").asLong(), q.path("messages_ready").asLong(),
                    q.path("messages_unacknowledged").asLong(), q.path("consumers").asInt(), q.path("exclusive").asBoolean(),
                    stats.path("publish_details").path("rate").asDouble(), stats.path("deliver_get_details").path("rate").asDouble(),
                    name.endsWith(".dlq"));
        }
    }
}
