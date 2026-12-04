package demo.slice.gateway;

import io.netty.channel.ConnectTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

/**
 * A stopped or unreachable service is a 503 with a problem detail, not an opaque 500. The SPA shows a
 * friendly message for it (try "docker compose stop catalog").
 */
@Component
@Order(-2) // before Spring Boot's DefaultErrorWebExceptionHandler
class UpstreamUnavailableHandler implements WebExceptionHandler {

    private static final String BODY = """
            {"type":"urn:slice:gateway:service-unavailable","title":"Service unavailable","status":503,\
            "detail":"A backend service is not reachable right now."}""";

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (!isUnreachable(ex) || exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        var buffer = response.bufferFactory().wrap(BODY.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private static boolean isUnreachable(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof UnknownHostException
                    || t instanceof ConnectTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
