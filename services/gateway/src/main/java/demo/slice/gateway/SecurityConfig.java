package demo.slice.gateway;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.server.DefaultServerOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.server.DefaultServerRedirectStrategy;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.HttpStatusServerEntryPoint;
import org.springframework.security.web.server.authentication.logout.ServerLogoutSuccessHandler;
import org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

/**
 * The gateway is the Backend for Frontend: it runs the OIDC login with Keycloak, keeps the tokens in
 * its server-side session and relays the access token to downstream services. The browser only holds
 * a session cookie plus a readable XSRF-TOKEN cookie for CSRF protection.
 */
@Configuration
class SecurityConfig {

    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("de", "en");

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http,
            ServerOAuth2AuthorizationRequestResolver authorizationRequestResolver,
            ServerLogoutSuccessHandler keycloakLogoutHandler) {
        var csrfHandler = new ServerCsrfTokenRequestAttributeHandler();
        return http
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health/**").permitAll()
                        .pathMatchers("/api/me", "/api/config").permitAll()
                        .pathMatchers("/api/ops/**").hasRole("admin")
                        .pathMatchers(HttpMethod.GET, "/api/menu/**", "/api/delivery/pizzeria").permitAll()
                        .pathMatchers("/api/**", "/sse/**").authenticated()
                        .anyExchange().permitAll()) // the SPA and its static assets
                .oauth2Login(login -> login
                        .authorizationRequestResolver(authorizationRequestResolver)
                        // API calls whose session can no longer get a token: 401 instead of a redirect to Keycloak
                        .authorizationRedirectStrategy(new SessionExpiry.ApiAwareRedirectStrategy()))
                // An unauthenticated API call gets 401 instead of a redirect; the SPA decides when to log in.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED)))
                .logout(logout -> logout.logoutSuccessHandler(keycloakLogoutHandler))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieServerCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(csrfHandler))
                // Spring Security's default "no-referrer" strips the Referer from map tile requests, and
                // OpenStreetMap's tile usage policy then answers with "403 Access blocked" tiles. Third parties
                // only learn the origin (http://localhost:8080/), never paths.
                .headers(headers -> headers.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .build();
    }

    /**
     * Keycloak realm roles (ID token claim "roles") become ROLE_* authorities of the gateway session, so the
     * gateway itself can authorize, e.g. the admin-only ops endpoints.
     */
    @Bean
    GrantedAuthoritiesMapper keycloakRolesMapper() {
        return authorities -> {
            Set<GrantedAuthority> mapped = new HashSet<>(authorities);
            for (GrantedAuthority authority : authorities) {
                if (authority instanceof OidcUserAuthority oidc) {
                    List<String> roles = oidc.getIdToken().getClaimAsStringList("roles");
                    if (roles != null) {
                        roles.forEach(role -> mapped.add(new SimpleGrantedAuthority("ROLE_" + role)));
                    }
                }
            }
            return mapped;
        };
    }

    /** Reactive CSRF tokens are lazy; subscribing makes sure the XSRF-TOKEN cookie is always issued. */
    @Bean
    WebFilter csrfCookieWebFilter() {
        return (exchange, chain) -> {
            Mono<CsrfToken> token = exchange.getAttributeOrDefault(CsrfToken.class.getName(), Mono.empty());
            return token.then(chain.filter(exchange));
        };
    }

    /**
     * Adds PKCE and forwards the SPA language (?lang=de) as ui_locales, so the Keycloak login page
     * matches the app.
     */
    @Bean
    ServerOAuth2AuthorizationRequestResolver authorizationRequestResolver(ReactiveClientRegistrationRepository clients) {
        var delegate = new DefaultServerOAuth2AuthorizationRequestResolver(clients);
        delegate.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
        return new ServerOAuth2AuthorizationRequestResolver() {
            @Override
            public Mono<OAuth2AuthorizationRequest> resolve(ServerWebExchange exchange) {
                return delegate.resolve(exchange).map(request -> withUiLocales(request, exchange));
            }

            @Override
            public Mono<OAuth2AuthorizationRequest> resolve(ServerWebExchange exchange, String clientRegistrationId) {
                return delegate.resolve(exchange, clientRegistrationId).map(request -> withUiLocales(request, exchange));
            }
        };
    }

    private static OAuth2AuthorizationRequest withUiLocales(OAuth2AuthorizationRequest request, ServerWebExchange exchange) {
        String lang = exchange.getRequest().getQueryParams().getFirst("lang");
        if (lang == null || !SUPPORTED_LANGUAGES.contains(lang)) {
            return request;
        }
        String uri = UriComponentsBuilder.fromUriString(request.getAuthorizationRequestUri())
                .queryParam("ui_locales", lang)
                .build(true)
                .toUriString();
        return OAuth2AuthorizationRequest.from(request)
                .additionalParameters(params -> params.put("ui_locales", lang))
                .authorizationRequestUri(uri)
                .build();
    }

    /**
     * RP-initiated logout at Keycloak. Spring's OIDC logout handler needs the end_session_endpoint from
     * discovery, which we skip because of the issuer split, so the URL is built here from the public URL.
     */
    @Bean
    ServerLogoutSuccessHandler keycloakLogoutHandler(KeycloakProperties keycloak) {
        var redirect = new DefaultServerRedirectStrategy();
        return (webFilterExchange, authentication) -> {
            var request = webFilterExchange.getExchange().getRequest();
            String appUrl = UriComponentsBuilder.fromUri(request.getURI()).replacePath("/").replaceQuery(null).build().toUriString();
            var logoutUrl = UriComponentsBuilder
                    .fromUriString(keycloak.publicRealmUrl() + "/protocol/openid-connect/logout")
                    .queryParam("client_id", keycloak.clientId())
                    .queryParam("post_logout_redirect_uri", appUrl);
            if (authentication != null && authentication.getPrincipal() instanceof OidcUser user) {
                logoutUrl.queryParam("id_token_hint", user.getIdToken().getTokenValue());
            }
            URI location = logoutUrl.encode().build().toUri();
            return redirect.sendRedirect(webFilterExchange.getExchange(), location);
        };
    }
}
