package hr.tvz.salon.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import hr.tvz.salon.booking.ApiErrorHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The React application signs in with a session cookie: the session id changes on login,
 * logout invalidates it and every state-changing request carries a CSRF token.
 * HTTP Basic stays available for API clients such as curl or Postman. Those requests carry
 * an Authorization header, which a foreign site cannot add without passing CORS.
 */
@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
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
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "X-XSRF-TOKEN"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CookieCsrfTokenRepository csrfTokens,
                                            JdbcTemplate jdbc, ApiErrorHandler errors, ObjectMapper json) throws Exception {
        // Plain 401 without WWW-Authenticate: the browser never shows or caches a Basic login dialog.
        AuthenticationEntryPoint unauthorized = (request, response, ex) ->
            write(response, json, errors.body(HttpStatus.UNAUTHORIZED, "error.prijava_je_potrebna"));
        AccessDeniedHandler forbidden = (request, response, ex) -> write(response, json, errors.body(HttpStatus.FORBIDDEN,
            ex instanceof CsrfException ? "error.sigurnosni_token_nije_valjan" : "error.nemate_ovlasti_za_ovu_radnju"));
        return http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokens)
                .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                .ignoringRequestMatchers(request -> request.getHeader(HttpHeaders.AUTHORIZATION) != null)
                // Guest bookings use a private token in the JSON body and no cookie, so there is nothing to forge.
                .ignoringRequestMatchers("/api/bookings", "/api/bookings/manage/**", "/api/auth/register"))
            .requestCache(cache -> cache.disable())
            .sessionManagement(sessions -> sessions.sessionFixation(fixation -> fixation.changeSessionId()))
            .exceptionHandling(handling -> handling.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .addFilterAfter(new AccountStatusFilter(jdbc), BasicAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/services", "/api/employees", "/api/availability", "/api/site-text").permitAll()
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
            .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
            .build();
    }

    private static void write(HttpServletResponse response, ObjectMapper json, ApiErrorHandler.ApiError body)
            throws IOException {
        response.setStatus(body.status());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), body);
    }

    private record Account(String email, String passwordHash, String role, boolean active) {}
}
