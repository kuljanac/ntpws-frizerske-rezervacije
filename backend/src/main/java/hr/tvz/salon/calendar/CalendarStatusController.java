package hr.tvz.salon.calendar;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stanje sinkronizacije za administraciju ({@code GET /api/admin/calendar/status}, samo ADMIN prema
 * {@code SecurityConfig}). Jednim upitom vraća je li integracija uključena, broj zapisa u redu, broj
 * zapisa s barem jednim neuspjelim pokušajem, vrijeme zadnje uspješne sinkronizacije te zadnju pogrešku
 * i njezino vrijeme. Radi i kad je integracija isključena.
 */
@RestController
class CalendarStatusController {
    private final JdbcTemplate jdbc;
    private final boolean enabled;

    CalendarStatusController(JdbcTemplate jdbc, @Value("${salon.google-calendar.enabled:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    @GetMapping("/api/admin/calendar/status")
    public Status status() {
        return jdbc.queryForObject("""
            SELECT count(*) AS pending, count(*) FILTER (WHERE attempts > 0) AS retrying,
                (SELECT max(calendar_synced_at) FROM appointments) AS last_success_at,
                (SELECT last_error FROM google_calendar_queue WHERE last_error IS NOT NULL
                 ORDER BY last_attempt_at DESC LIMIT 1) AS last_error,
                max(last_attempt_at) FILTER (WHERE last_error IS NOT NULL) AS last_error_at
            FROM google_calendar_queue
            """, (rs, row) -> new Status(enabled, rs.getLong("pending"), rs.getLong("retrying"),
                instant(rs.getTimestamp("last_success_at")), rs.getString("last_error"),
                instant(rs.getTimestamp("last_error_at"))));
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    record Status(boolean enabled, long pending, long retrying, Instant lastSuccessAt, String lastError,
                  Instant lastErrorAt) {}
}
