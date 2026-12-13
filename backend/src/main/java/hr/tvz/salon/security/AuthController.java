package hr.tvz.salon.security;

import hr.tvz.salon.booking.BookingException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Korisnički račun preko sesijskog kolačića: registracija, prijava, CSRF kolačić, profil i promjena
 * lozinke ({@code /api/auth/**}). Odjavu obrađuje sam Spring Security ({@code logout} u
 * {@link SecurityConfig}). Upiti koriste {@link JdbcTemplate} s vezanim parametrima, a lozinke se
 * spremaju i provjeravaju kao BCrypt hash ({@link PasswordEncoder}).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final CsrfTokenRepository csrfTokens;
    private final SecurityContextRepository sessions = new HttpSessionSecurityContextRepository();
    // Unknown e-mail addresses still pay for one BCrypt check, so timing does not reveal registered accounts.
    private final String unknownAccountHash;

    public AuthController(JdbcTemplate jdbc, PasswordEncoder encoder, CsrfTokenRepository csrfTokens) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.csrfTokens = csrfTokens;
        this.unknownAccountHash = encoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Registracija: e-mail se sprema malim slovima, lozinka mora imati od 12 znakova do 72 bajta i sprema
     * se kao BCrypt hash. Uloga je uvijek CUSTOMER jer {@link RegisterRequest} nema polje za ulogu, pa se
     * poslani {@code role} zanemaruje. Jedinstveni indeks na {@code LOWER(email)} odbija postojeći e-mail (409).
     */
    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Passwords.requireValid(request.password());
        try {
            Long id = jdbc.queryForObject(
                "INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'CUSTOMER') RETURNING id",
                Long.class, email, encoder.encode(request.password())
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(new RegistrationResponse(id, email, "CUSTOMER"));
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "error.e_mail_je_vec_registriran");
        }
    }

    /**
     * Prijava u sesiju (zahtjev mora nositi CSRF token):
     * <ol>
     *   <li>račun se traži po e-mailu bez obzira na velika i mala slova;</li>
     *   <li>BCrypt provjera izvodi se i za nepoznat e-mail, nad {@code unknownAccountHash}, pa vrijeme
     *       odgovora ne otkriva koji su e-mailovi registrirani;</li>
     *   <li>pogrešan e-mail i pogrešna lozinka daju istu poruku (401), a deaktiviran račun (403) otkriva
     *       se tek uz ispravnu lozinku;</li>
     *   <li>ID sesije se mijenja ({@code changeSessionId}) protiv session fixation napada, u sesiju se
     *       sprema {@link SessionUser} s trenutnom {@code session_version}, a CSRF token se obnavlja.</li>
     * </ol>
     * Kolačić sesije ({@code JSESSIONID}) je HttpOnly i SameSite=Lax (postavke u application.yml).
     */
    @PostMapping("/login")
    public AccountResponse login(@Valid @RequestBody LoginRequest input, HttpServletRequest request,
                                 HttpServletResponse response) {
        var found = jdbc.query("""
            SELECT id, email, password_hash, role, active, session_version FROM app_users WHERE LOWER(email) = ?
            """, (rs, i) -> new Credentials(rs.getLong("id"), rs.getString("email"), rs.getString("password_hash"),
                rs.getString("role"), rs.getBoolean("active"), rs.getInt("session_version")),
            input.email().strip().toLowerCase(Locale.ROOT));
        Credentials account = found.isEmpty() ? null : found.get(0);
        boolean matches = Passwords.fitsBcrypt(input.password())
            && encoder.matches(input.password(), account == null ? unknownAccountHash : account.passwordHash());
        if (account == null || !matches) {
            throw new BookingException(HttpStatus.UNAUTHORIZED, "error.pogresan_e_mail_ili_lozinka");
        }
        if (!account.active()) {
            throw new BookingException(HttpStatus.FORBIDDEN, "error.racun_je_deaktiviran");
        }
        // A new session id after login prevents session fixation; the CSRF token is renewed as well.
        request.getSession(true);
        request.changeSessionId();
        signIn(new SessionUser(account.id(), account.email(), account.version()), account.role(), request, response);
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
        return account(account.email());
    }

    /** Lets the React app obtain the XSRF-TOKEN cookie before its first state-changing request. */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf() {
    }

    @GetMapping("/me")
    public AccountResponse me(Principal principal) {
        return account(principal.getName());
    }

    /** Mijenja samo prikazno ime; ostala polja u tijelu (npr. {@code role}, {@code email}) se zanemaruju. */
    @PutMapping("/me")
    public AccountResponse updateProfile(Principal principal, @Valid @RequestBody ProfileRequest input) {
        jdbc.update("UPDATE app_users SET display_name = ?, updated_at = now() WHERE LOWER(email) = ?",
            input.displayName().strip(), principal.getName().toLowerCase(Locale.ROOT));
        return me(principal);
    }

    /**
     * Promjena lozinke: provjerava trenutnu lozinku, pravila za novu i da se nova razlikuje od stare.
     * Povećanje {@code session_version} poništava sve ostale sesije tog računa (provjerava ih
     * {@link AccountStatusFilter}). Trenutna sesija dobiva novi ID i novu verziju, pa korisnik ostaje prijavljen.
     */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication actor, @Valid @RequestBody PasswordChangeRequest input,
                               HttpServletRequest request, HttpServletResponse response) {
        String email = actor.getName().toLowerCase(Locale.ROOT);
        String hash = jdbc.queryForObject("SELECT password_hash FROM app_users WHERE LOWER(email) = ?", String.class, email);
        if (!Passwords.fitsBcrypt(input.currentPassword()) || !encoder.matches(input.currentPassword(), hash)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.trenutna_lozinka_nije_ispravna");
        }
        Passwords.requireValid(input.newPassword());
        if (encoder.matches(input.newPassword(), hash)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.nova_lozinka_mora_biti_drukcija");
        }
        // Raising session_version signs out every other session of this account.
        Integer version = jdbc.queryForObject("""
            UPDATE app_users SET password_hash = ?, session_version = session_version + 1, updated_at = now()
            WHERE LOWER(email) = ? RETURNING session_version
            """, Integer.class, encoder.encode(input.newPassword()), email);
        if (actor.getPrincipal() instanceof SessionUser user) {
            request.changeSessionId();
            String role = actor.getAuthorities().iterator().next().getAuthority().substring("ROLE_".length());
            signIn(new SessionUser(user.id(), user.email(), version), role, request, response);
        }
    }

    /** Sprema SecurityContext s korisnikom u HTTP sesiju; sljedeći zahtjevi čitaju prijavu iz sesije. */
    private void signIn(SessionUser user, String role, HttpServletRequest request, HttpServletResponse response) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(user.authentication(role));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
    }

    private AccountResponse account(String email) {
        return jdbc.queryForObject(
            "SELECT id, email, role, display_name FROM app_users WHERE LOWER(email) = ?",
            (rs, i) -> new AccountResponse(rs.getLong("id"), rs.getString("email"),
                rs.getString("role"), rs.getString("display_name")),
            email.toLowerCase(Locale.ROOT)
        );
    }

    // JSON oblici zahtjeva i odgovora; ograničenja (@NotBlank, @Size, @Email) provjeravaju se zbog @Valid.
    public record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(min = 12, max = 72) String password) {}
    public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {}
    public record PasswordChangeRequest(@NotBlank @Size(max = 200) String currentPassword,
                                        @NotBlank @Size(min = 12, max = 72) String newPassword) {}
    public record RegistrationResponse(Long id, String email, String role) {}
    public record ProfileRequest(@NotBlank @Size(max = 80) String displayName) {}
    public record AccountResponse(Long id, String email, String role, String displayName) {}
    private record Credentials(long id, String email, String passwordHash, String role, boolean active, int version) {}
}
