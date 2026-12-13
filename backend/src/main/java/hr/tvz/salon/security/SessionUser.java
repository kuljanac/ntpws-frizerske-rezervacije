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
 *
 * <p>Podaci o prijavljenom korisniku koje {@code AuthController} nakon prijave sprema u HTTP sesiju
 * (zato je {@link Serializable}): ID, e-mail i verzija sesije. Uloga se ne pamti ovdje, nego se dodaje
 * kao ovlast {@code ROLE_...} metodom {@link #authentication}, pa je {@link AccountStatusFilter} može
 * osvježiti bez nove prijave.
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
