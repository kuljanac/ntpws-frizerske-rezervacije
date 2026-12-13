package hr.tvz.salon.admin;

import hr.tvz.salon.booking.BookingException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN account management. An administrator cannot change their own role or deactivate
 * themselves, so the system always keeps at least one active administrator.
 *
 * <p>Upravljanje korisničkim računima: popis s pretragom po e-mailu ili prikaznom imenu, filtrima uloge
 * i statusa te straničenjem po 20 zapisa; promjena uloge te aktivacija i deaktivacija. Promjena uloge
 * vrijedi od sljedećeg zahtjeva tog korisnika, jer je {@code AccountStatusFilter} čita iz baze pri svakom
 * zahtjevu. Deaktivacija povećava {@code session_version}, pa se već otvorene sesije poništavaju.
 * Pokušaj izmjene vlastitog računa daje 403.
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {
    private static final int PAGE_SIZE = 20;
    private static final String ROLES = "CUSTOMER|EMPLOYEE|EDITOR|ADMIN";
    private static final String COLUMNS = "id, email, display_name, role, active, created_at, updated_at";
    private static final RowMapper<UserRow> ROW = (rs, i) -> new UserRow(rs.getLong("id"), rs.getString("email"),
        rs.getString("display_name"), rs.getString("role"), rs.getBoolean("active"),
        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    private final JdbcTemplate jdbc;

    public AdminUserController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Popis korisnika, najnoviji prvi. Prazan filtar ne ograničava ništa ({@code CAST(? AS ...) IS NULL}),
     * a dohvaća se jedan zapis više od stranice da bi se znalo postoji li sljedeća ({@code hasMore}).
     */
    @GetMapping
    public UserPage users(@RequestParam(defaultValue = "") @Size(max = 120) String q,
                          @RequestParam(required = false) @Pattern(regexp = ROLES) String role,
                          @RequestParam(required = false) Boolean active,
                          @RequestParam(defaultValue = "0") @PositiveOrZero int page) {
        String query = q.strip();
        List<UserRow> rows = jdbc.query("SELECT " + COLUMNS + """
             FROM app_users
            WHERE (strpos(lower(email), lower(?)) > 0 OR strpos(lower(coalesce(display_name, '')), lower(?)) > 0)
              AND (CAST(? AS text) IS NULL OR role = ?)
              AND (CAST(? AS boolean) IS NULL OR active = ?)
            ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
            """, ROW, query, query, role, role, active, active, PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        return new UserPage(rows.subList(0, Math.min(PAGE_SIZE, rows.size())), rows.size() > PAGE_SIZE);
    }

    @PutMapping("/{id}/role")
    public UserRow changeRole(@PathVariable @Positive long id, @Valid @RequestBody RoleInput input, Authentication actor) {
        requireOtherAccount(id, actor);
        requireUpdated(jdbc.update("UPDATE app_users SET role = ?, updated_at = now() WHERE id = ?", input.role(), id));
        return user(id);
    }

    @PutMapping("/{id}/active")
    public UserRow changeActive(@PathVariable @Positive long id, @Valid @RequestBody ActiveInput input,
                                Authentication actor) {
        requireOtherAccount(id, actor);
        // Deactivation raises session_version, so already open sessions stay invalid after reactivation too.
        requireUpdated(jdbc.update("""
            UPDATE app_users SET active = ?, updated_at = now(),
                session_version = session_version + CASE WHEN ? THEN 0 ELSE 1 END
            WHERE id = ?
            """, input.active(), input.active(), id));
        return user(id);
    }

    private void requireOtherAccount(long id, Authentication actor) {
        Long own = jdbc.query("SELECT id FROM app_users WHERE lower(email) = lower(?)",
            rs -> rs.next() ? rs.getLong(1) : null, actor.getName());
        if (own != null && own == id) {
            throw new BookingException(HttpStatus.FORBIDDEN, "error.ne_mozete_mijenjati_vlastiti_racun");
        }
    }

    private UserRow user(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM app_users WHERE id = ?", ROW, id).stream().findFirst()
            .orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "error.korisnik_nije_pronaden"));
    }

    private static void requireUpdated(int rows) {
        if (rows == 0) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.korisnik_nije_pronaden");
        }
    }

    // JSON oblici; uloga mora biti jedna od CUSTOMER, EMPLOYEE, EDITOR, ADMIN (@Pattern), inače 400.
    public record RoleInput(@NotNull @Pattern(regexp = ROLES) String role) {}
    public record ActiveInput(@NotNull Boolean active) {}
    public record UserRow(long id, String email, String displayName, String role, boolean active,
                          Instant createdAt, Instant updatedAt) {}
    public record UserPage(List<UserRow> items, boolean hasMore) {}
}
