package demo.slice.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the browser reaches Keycloak ({@code publicUrl}) versus where containers reach it
 * ({@code internalUrl}). See ARCHITECTURE.md §7.2 "issuer split".
 */
@ConfigurationProperties("slice.keycloak")
public record KeycloakProperties(String publicUrl, String internalUrl, String realm, String clientId) {

    public String publicRealmUrl() {
        return publicUrl + "/realms/" + realm;
    }
}
