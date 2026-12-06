package demo.slice.gateway;

import java.util.List;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;

/**
 * Tells the SPA who is logged in. Always 200, so the SPA can render a login button without error handling.
 * "Logged in" means: a session with a user <em>and</em> an authorized client, i.e. the gateway can still get
 * access tokens. A session whose client authorization is gone (refresh rejected) is invalidated here.
 */
@RestController
class MeController {

    private final ServerOAuth2AuthorizedClientRepository authorizedClients;

    MeController(ServerOAuth2AuthorizedClientRepository authorizedClients) {
        this.authorizedClients = authorizedClients;
    }

    @GetMapping("/api/me")
    Mono<Me> me(ServerWebExchange exchange) {
        return exchange.getPrincipal()
                .filter(OAuth2AuthenticationToken.class::isInstance)
                .cast(OAuth2AuthenticationToken.class)
                .filter(auth -> auth.getPrincipal() instanceof OidcUser)
                .flatMap(auth -> authorizedClients
                        .loadAuthorizedClient(auth.getAuthorizedClientRegistrationId(), auth, exchange)
                        .map(client -> Me.of((OidcUser) auth.getPrincipal()))
                        .switchIfEmpty(Mono.defer(() -> exchange.getSession().flatMap(WebSession::invalidate)
                                .thenReturn(Me.ANONYMOUS))))
                .defaultIfEmpty(Me.ANONYMOUS);
    }

    record Me(boolean authenticated, String id, String username, String name, String email, List<String> roles) {

        static final List<String> APP_ROLES = List.of("customer", "kitchen", "admin");
        static final Me ANONYMOUS = new Me(false, null, null, null, null, List.of());

        static Me of(OidcUser user) {
            List<String> roles = user.getClaimAsStringList("roles");
            return new Me(true, user.getSubject(), user.getPreferredUsername(), user.getFullName(), user.getEmail(),
                    roles == null ? List.of() : roles.stream().filter(APP_ROLES::contains).sorted().toList());
        }
    }
}
