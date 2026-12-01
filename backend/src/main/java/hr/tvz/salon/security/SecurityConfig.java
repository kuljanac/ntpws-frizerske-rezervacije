package hr.tvz.salon.security;

import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(JdbcTemplate jdbc) {
        return email -> {
            String normalized = email.trim().toLowerCase(java.util.Locale.ROOT);
            var users = jdbc.query(
                "SELECT email, password_hash, role, active FROM app_users WHERE LOWER(email) = ?",
                (rs, i) -> new Account(rs.getString("email"), rs.getString("password_hash"),
                                       rs.getString("role"), rs.getBoolean("active")),
                normalized
            );
            if (users.isEmpty()) {
                throw new UsernameNotFoundException("Invalid credentials");
            }
            var account = users.get(0);
            UserDetails result = User.withUsername(account.email())
                .password(account.passwordHash())
                .roles(account.role())
                .disabled(!account.active())
                .build();
            return result;
        };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${salon.frontend-origin:http://localhost:5173}") String frontendOrigin) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(frontendOrigin));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable()) // Stateless HTTP Basic API; no cookie-based auth.
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/services", "/api/employees", "/api/availability").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/bookings").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/bookings/manage", "/api/bookings/manage/availability",
                    "/api/bookings/manage/reschedule", "/api/bookings/manage/cancel").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/news", "/api/news/*", "/api/news/*/image").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/cms/categories").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/cms/categories/*", "/api/cms/articles/*/publication").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/cms/categories/*", "/api/cms/articles/*").hasRole("ADMIN")
                .requestMatchers("/api/cms/**").hasAnyRole("ADMIN", "EDITOR")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/auth/**").authenticated()
                .anyRequest().denyAll())
            .httpBasic(Customizer.withDefaults())
            .build();
    }

    private record Account(String email, String passwordHash, String role, boolean active) {}
}
