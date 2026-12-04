package demo.slice.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * Server-Sent Events. The SSE event name is the message type (e.g. "order.status-changed"), the data is the
 * event JSON. A comment every 15 s keeps proxies from closing idle connections.
 */
@RestController
@RequestMapping(path = "/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
class SseController {

    private static final Duration HEARTBEAT = Duration.ofSeconds(15);

    private final EventStream stream;

    SseController(EventStream stream) {
        this.stream = stream;
    }

    /** Everything about the logged-in customer's own orders. */
    @GetMapping("/me")
    Flux<ServerSentEvent<Object>> me(@AuthenticationPrincipal Jwt jwt) {
        String customerId = jwt.getSubject();
        return sse(delivered -> Audience.forCustomer(delivered.event(), customerId));
    }

    @GetMapping("/kitchen")
    Flux<ServerSentEvent<Object>> kitchen() {
        return sse(delivered -> Audience.forKitchen(delivered.event()));
    }

    @GetMapping("/ops")
    Flux<ServerSentEvent<Object>> ops() {
        return sse(delivered -> true);
    }

    private Flux<ServerSentEvent<Object>> sse(Predicate<EventStream.Delivered> visible) {
        Flux<ServerSentEvent<Object>> hello = Flux.just(ServerSentEvent.<Object>builder()
                .event("hello").data(Map.of("connectedAt", Instant.now())).build());
        Flux<ServerSentEvent<Object>> events = stream.events()
                .filter(visible)
                .map(d -> ServerSentEvent.<Object>builder(d.event()).id(d.id()).event(d.type()).build());
        Flux<ServerSentEvent<Object>> heartbeat = Flux.interval(HEARTBEAT)
                .map(tick -> ServerSentEvent.<Object>builder().comment("keep-alive").build());
        return Flux.merge(hello, events, heartbeat);
    }
}
