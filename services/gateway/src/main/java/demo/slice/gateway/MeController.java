package demo.slice.gateway;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tells the SPA who is logged in. Always 200, so the SPA can render a login button without error handling. */
@RestController
class MeController {

    @GetMapping("/api/me")
    Me me(@AuthenticationPrincipal OidcUser user) {
        if (user == null) {
            return Me.ANONYMOUS;
        }
        List<String> roles = user.getClaimAsStringList("roles");
        return new Me(true, user.getSubject(), user.getPreferredUsername(), user.getFullName(), user.getEmail(),
                roles == null ? List.of() : roles.stream().filter(Me.APP_ROLES::contains).sorted().toList());
    }

    record Me(boolean authenticated, String id, String username, String name, String email, List<String> roles) {

        static final List<String> APP_ROLES = List.of("customer", "kitchen", "admin");
        static final Me ANONYMOUS = new Me(false, null, null, null, null, List.of());
    }
}
