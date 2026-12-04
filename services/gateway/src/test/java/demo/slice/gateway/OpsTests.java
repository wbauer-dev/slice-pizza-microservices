package demo.slice.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockOidcLogin;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "RABBITMQ_MANAGEMENT_URL=http://localhost:1"
})
@AutoConfigureWebTestClient
class OpsTests {

    @Autowired
    WebTestClient client;

    @Autowired
    GrantedAuthoritiesMapper rolesMapper;

    @Test
    void keycloakRolesBecomeAuthorities() {
        var idToken = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", "admin-id", "roles", List.of("admin", "kitchen")));

        var mapped = rolesMapper.mapAuthorities(List.of(new OidcUserAuthority(idToken)));

        assertThat(mapped).extracting(Object::toString).contains("ROLE_admin", "ROLE_kitchen");
    }

    @Test
    void opsIsForAdminsOnly() {
        client.get().uri("/api/ops/health").exchange().expectStatus().isUnauthorized();
        client.mutateWith(mockOidcLogin().authorities(new SimpleGrantedAuthority("ROLE_customer")))
                .get().uri("/api/ops/health").exchange().expectStatus().isForbidden();
    }

    @Test
    void healthReportsUnreachableServicesAsDown() {
        client.mutateWith(mockOidcLogin().authorities(new SimpleGrantedAuthority("ROLE_admin")))
                .get().uri("/api/ops/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.name == 'rabbitmq')].status").isEqualTo("DOWN")
                .jsonPath("$[?(@.name == 'gateway')]").exists();
    }

    @Test
    void onlyDeadLetterQueuesCanBePurged() {
        client.mutateWith(mockOidcLogin().authorities(new SimpleGrantedAuthority("ROLE_admin"))).mutateWith(csrf())
                .post().uri("/api/ops/queues/order.events/purge").exchange()
                .expectStatus().isBadRequest();
    }
}
