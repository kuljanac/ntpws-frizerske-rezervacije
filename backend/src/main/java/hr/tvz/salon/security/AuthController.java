package hr.tvz.salon.security;

import hr.tvz.salon.booking.BookingException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    public AuthController(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.password().isBlank()) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "Lozinka nije valjana");
        }
        try {
            Long id = jdbc.queryForObject(
                "INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'CUSTOMER') RETURNING id",
                Long.class, email, encoder.encode(request.password())
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(new RegistrationResponse(id, email, "CUSTOMER"));
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "E-mail je već registriran");
        }
    }

    @GetMapping("/me")
    public AccountResponse me(Principal principal) {
        return jdbc.queryForObject(
            "SELECT id, email, role, display_name FROM app_users WHERE LOWER(email) = ?",
            (rs, i) -> new AccountResponse(rs.getLong("id"), rs.getString("email"),
                rs.getString("role"), rs.getString("display_name")),
            principal.getName().toLowerCase(Locale.ROOT)
        );
    }

    @PutMapping("/me")
    public AccountResponse updateProfile(Principal principal, @Valid @RequestBody ProfileRequest input) {
        jdbc.update("UPDATE app_users SET display_name = ? WHERE LOWER(email) = ?",
            input.displayName().strip(), principal.getName().toLowerCase(Locale.ROOT));
        return me(principal);
    }

    public record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(min = 12, max = 72) String password) {}
    public record RegistrationResponse(Long id, String email, String role) {}
    public record ProfileRequest(@NotBlank @Size(max = 80) String displayName) {}
    public record AccountResponse(Long id, String email, String role, String displayName) {}
}
