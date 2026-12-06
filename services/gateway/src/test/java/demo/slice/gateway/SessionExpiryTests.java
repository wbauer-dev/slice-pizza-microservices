package demo.slice.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/** A session that can no longer get tokens ends with a 401 for API calls – never a 500 or a redirect. */
class SessionExpiryTests {

    private static MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path));
    }

    @Test
    void rejectedRefreshTokenIs401AndEndsTheSession() {
        var exchange = exchange("/api/kitchen/tickets");
        var session = exchange.getSession().block();
        session.getAttributes().put("user", "chef");
        session.start();

        new SessionExpiry.RefreshFailureHandler()
                .handle(exchange, new ClientAuthorizationException(new OAuth2Error("invalid_grant", "Session not active", null), "keycloak"))
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("urn:slice:gateway:session-expired");
        assertThat(session.isExpired() || session.getAttributes().isEmpty()).as("session invalidated").isTrue();
    }

    @Test
    void otherErrorsAreNotTouched() {
        var error = new IllegalStateException("boom");
        var result = new SessionExpiry.RefreshFailureHandler().handle(exchange("/api/menu"), error);
        org.assertj.core.api.Assertions.assertThatThrownBy(result::block).isSameAs(error);
    }

    @Test
    void reauthorizationRedirectBecomes401ForApiAndStreamCalls() {
        var strategy = new SessionExpiry.ApiAwareRedirectStrategy();
        URI keycloak = URI.create("http://localhost:8180/realms/pizza/protocol/openid-connect/auth");

        for (String path : new String[] {"/api/orders", "/sse/me"}) {
            var api = exchange(path);
            strategy.sendRedirect(api, keycloak).block();
            assertThat(api.getResponse().getStatusCode()).as(path).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        var login = exchange("/oauth2/authorization/keycloak");
        strategy.sendRedirect(login, keycloak).block();
        assertThat(login.getResponse().getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(login.getResponse().getHeaders().getLocation()).isEqualTo(keycloak);
    }
}
