package hr.tvz.salon.security;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AdminBootstrap {
    @Bean
    ApplicationRunner bootstrapAdmin(
            JdbcTemplate jdbc, PasswordEncoder encoder,
            @Value("${SALON_ADMIN_EMAIL:}") String email,
            @Value("${SALON_ADMIN_PASSWORD:}") String password) {
        return args -> {
            if (email.isBlank() && password.isBlank()) {
                return;
            }
            if (email.isBlank() || password.length() < 12) {
                throw new IllegalStateException("Admin bootstrap requires email and password of at least 12 characters");
            }
            String normalized = email.trim().toLowerCase(Locale.ROOT);
            jdbc.update(
                "INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'ADMIN') " +
                "ON CONFLICT DO NOTHING",
                normalized, encoder.encode(password)
            );
        };
    }
}
