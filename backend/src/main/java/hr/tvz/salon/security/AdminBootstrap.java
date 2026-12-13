package hr.tvz.salon.security;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Creates the administrator and, for local demonstrations, an editor and a registered customer.
 * Credentials come from process variables only; existing accounts are never overwritten.
 *
 * <p>Izvodi se jednom pri pokretanju aplikacije ({@link ApplicationRunner}), nakon Flyway migracija.
 * Podaci dolaze iz varijabli {@code SALON_ADMIN_EMAIL} i {@code SALON_ADMIN_PASSWORD} te istih za
 * {@code SALON_EDITOR_} i {@code SALON_USER_}; lokalno ih postavlja {@code scripts/Local-Environment.ps1}.
 * Prazan par se preskače, a nepotpun par ili neispravna lozinka zaustavljaju pokretanje.
 * {@code ON CONFLICT DO NOTHING} ostavlja postojeći račun netaknutim.
 */
@Configuration
public class AdminBootstrap {
    @Bean
    ApplicationRunner bootstrapAdmin(
            JdbcTemplate jdbc, PasswordEncoder encoder,
            @Value("${SALON_ADMIN_EMAIL:}") String email,
            @Value("${SALON_ADMIN_PASSWORD:}") String password,
            @Value("${SALON_EDITOR_EMAIL:}") String editorEmail,
            @Value("${SALON_EDITOR_PASSWORD:}") String editorPassword,
            @Value("${SALON_USER_EMAIL:}") String userEmail,
            @Value("${SALON_USER_PASSWORD:}") String userPassword) {
        return args -> {
            create(jdbc, encoder, email, password, "ADMIN", "Administrator salona");
            create(jdbc, encoder, editorEmail, editorPassword, "EDITOR", "Iva Urednica");
            create(jdbc, encoder, userEmail, userPassword, "CUSTOMER", "Petra Klijentica");
        };
    }

    private static void create(JdbcTemplate jdbc, PasswordEncoder encoder, String email, String password,
                               String role, String displayName) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        if (email.isBlank() || password.length() < Passwords.MIN_LENGTH || !Passwords.fitsBcrypt(password)) {
            throw new IllegalStateException(role + " bootstrap requires email and password of 12 to 72 bytes");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        jdbc.update(
            "INSERT INTO app_users (email, password_hash, role, display_name) VALUES (?, ?, ?, ?) " +
            "ON CONFLICT DO NOTHING",
            normalized, encoder.encode(password), role, displayName
        );
    }
}
