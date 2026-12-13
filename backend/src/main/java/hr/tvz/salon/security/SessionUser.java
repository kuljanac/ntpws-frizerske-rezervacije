package hr.tvz.salon.security;

import java.io.Serializable;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Principal stored in the HTTP session after login. {@code version} is compared with
 * app_users.session_version on every request, so a password change or deactivation
 * ends sessions that are already open.
 */
public record SessionUser(long id, String email, int version) implements AuthenticatedPrincipal, Serializable {

    @Override
    public String getName() {
        return email;
    }

    Authentication authentication(String role) {
        return UsernamePasswordAuthenticationToken.authenticated(this, null,
            List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
