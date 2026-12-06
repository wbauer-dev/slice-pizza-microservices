package demo.slice.gateway;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.web.server.DefaultServerRedirectStrategy;
import org.springframework.security.web.server.ServerRedirectStrategy;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;

/**
 * When the gateway can no longer get an access token for a session – typically because Keycloak ended the
 * session (restart, logout elsewhere, expiry) and the refresh token is rejected – the session is over.
 * API and stream calls then get a plain 401 and the gateway session is invalidated, so {@code /api/me} reports
 * "logged out" and the SPA can react. Without this, the first call failed with 500 and every later one was
 * redirected to Keycloak, which a {@code fetch()} cannot follow (a flood of CORS errors in the browser console).
 */
final class SessionExpiry {

    static final URI TYPE = URI.create("urn:slice:gateway:session-expired");

    private static final String BODY = """
            {"type":"urn:slice:gateway:session-expired","title":"Session expired","status":401,\
            "detail":"The login session has ended. Please log in again."}""";

    private SessionExpiry() {
    }

    static boolean isApiCall(ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        return path.startsWith("/api/") || path.startsWith("/sse/");
    }

    static Mono<Void> respond(ServerWebExchange exchange) {
        var response = exchange.getResponse();
        if (response.isCommitted()) {
            return exchange.getSession().flatMap(WebSession::invalidate);
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        var body = response.bufferFactory().wrap(BODY.getBytes(StandardCharsets.UTF_8));
        return exchange.getSession().flatMap(WebSession::invalidate).then(response.writeWith(Mono.just(body)));
    }

    /** The refresh token was rejected while relaying a token (e.g. "invalid_grant: Session not active"). */
    @Component
    @Order(-2) // before Spring Boot's DefaultErrorWebExceptionHandler, which would answer 500
    static class RefreshFailureHandler implements WebExceptionHandler {

        @Override
        public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
            for (Throwable t = ex; t != null; t = t.getCause()) {
                if (t instanceof OAuth2AuthorizationException) {
                    return respond(exchange);
                }
            }
            return Mono.error(ex);
        }
    }

    /**
     * Spring Security re-authorizes a client by redirecting to Keycloak. That is right for page navigation, but
     * not for API and stream calls, which get a 401 instead.
     */
    static class ApiAwareRedirectStrategy implements ServerRedirectStrategy {

        private final ServerRedirectStrategy browser = new DefaultServerRedirectStrategy();

        @Override
        public Mono<Void> sendRedirect(ServerWebExchange exchange, URI location) {
            return isApiCall(exchange) ? respond(exchange) : browser.sendRedirect(exchange, location);
        }
    }
}
