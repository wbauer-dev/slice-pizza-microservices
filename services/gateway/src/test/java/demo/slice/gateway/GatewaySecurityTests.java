package demo.slice.gateway;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockOidcLogin;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Verifies the BFF contract the SPA relies on, without a running Keycloak. */
@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "CATALOG_URL=http://localhost:1", // nothing listens there
        "DELIVERY_URL=http://localhost:1"
})
@AutoConfigureWebTestClient
class GatewaySecurityTests {

    @Autowired
    WebTestClient client;

    @Test
    void anonymousUserGetsAnonymousMeAndAnXsrfCookie() {
        client.get().uri("/api/me").exchange()
                .expectStatus().isOk()
                .expectCookie().exists("XSRF-TOKEN")
                .expectBody().jsonPath("$.authenticated").isEqualTo(false);
    }

    @Test
    void loggedInUserSeesOnlyAppRoles() {
        client.mutateWith(mockOidcLogin().idToken(token -> token
                        .subject("user-123")
                        .claim("preferred_username", "anna")
                        .claim("name", "Anna Demo")
                        .claim("roles", List.of("default-roles-pizza", "customer", "offline_access"))))
                .get().uri("/api/me").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.authenticated").isEqualTo(true)
                .jsonPath("$.id").isEqualTo("user-123")
                .jsonPath("$.username").isEqualTo("anna")
                .jsonPath("$.roles").isEqualTo(List.of("customer"));
    }

    @Test
    void protectedApiAnswers401InsteadOfRedirecting() {
        client.get().uri("/api/orders").exchange().expectStatus().isUnauthorized();
        client.get().uri("/sse/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void mutatingRequestsNeedCsrfToken() {
        client.mutateWith(mockOidcLogin())
                .post().uri("/api/orders").exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void loginStartsAuthorizationCodeFlowWithPkceAndLocale() {
        client.mutateWith(csrf())
                .get().uri("/oauth2/authorization/keycloak?lang=de").exchange()
                .expectStatus().is3xxRedirection()
                .expectHeader().value("Location", location -> org.assertj.core.api.Assertions.assertThat(location)
                        .startsWith("http://localhost:8180/realms/pizza/protocol/openid-connect/auth")
                        .contains("code_challenge_method=S256")
                        .contains("ui_locales=de"));
    }

    @Test
    void unreachableServiceIsA503ProblemDetail() {
        client.get().uri("/api/menu").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType("application/problem+json")
                .expectBody().jsonPath("$.type").isEqualTo("urn:slice:gateway:service-unavailable");
    }

    @Test
    void pizzeriaLocationIsPublicCouriersAreNot() {
        // passes security and reaches routing (no delivery service in this test, hence 503 instead of 401)
        client.get().uri("/api/delivery/pizzeria").exchange().expectStatus().isEqualTo(503);
        client.get().uri("/api/delivery/couriers").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void frontendConfigIsPublicAndDefaultsToOpenStreetMap() {
        client.get().uri("/api/config").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.map.tileUrl").isEqualTo("https://tile.openstreetmap.org/{z}/{x}/{y}.png");
    }

    @Test
    void pagesKeepTheOriginAsRefererForThirdParties() {
        // OpenStreetMap blocks tile requests without a Referer ("403 Access blocked" tiles)
        client.get().uri("/api/me").exchange()
                .expectHeader().valueEquals("Referrer-Policy", "strict-origin-when-cross-origin");
    }
}
