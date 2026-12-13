package hr.tvz.salon.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-reads the signed-in account on each request. A deactivated account, or one whose password
 * changed in another session, loses its session immediately; a changed role applies at once.
 * HTTP Basic requests do not need this because they are authenticated against the database each time.
 *
 * <p>Filtar se izvodi jednom po zahtjevu, odmah iza HTTP Basic filtra ({@code SecurityConfig}). Za
 * korisnika prijavljenog sesijom ({@link SessionUser}) čita {@code role}, {@code active} i
 * {@code session_version} iz baze. Ako račun više ne postoji, deaktiviran je ili se verzija razlikuje
 * od one spremljene pri prijavi (lozinka je promijenjena), briše sigurnosni kontekst i poništava sesiju:
 * zahtjev nastavlja kao anoniman, pa zaštićena ruta vraća 401. Ako se promijenila samo uloga, nova
 * uloga sprema se u sesiju i vrijedi već za ovaj zahtjev.
 */
final class AccountStatusFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;
    private final SecurityContextRepository sessions = new HttpSessionSecurityContextRepository();

    AccountStatusFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionUser user) {
            var accounts = jdbc.query("SELECT role, active, session_version FROM app_users WHERE id = ?",
                (rs, row) -> new Status(rs.getString("role"), rs.getBoolean("active"), rs.getInt("session_version")),
                user.id());
            Status current = accounts.isEmpty() ? null : accounts.get(0);
            if (current == null || !current.active() || current.version() != user.version()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            } else if (authentication.getAuthorities().stream()
                    .noneMatch(authority -> authority.getAuthority().equals("ROLE_" + current.role()))) {
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(user.authentication(current.role()));
                SecurityContextHolder.setContext(context);
                sessions.saveContext(context, request, response);
            }
        }
        chain.doFilter(request, response);
    }

    private record Status(String role, boolean active, int version) {}
}
