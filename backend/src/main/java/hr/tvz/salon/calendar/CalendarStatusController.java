package hr.tvz.salon.calendar;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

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
            SELECT count(*) AS pending, count(*) FILTER (WHERE attempts > 0) AS retrying
            FROM google_calendar_queue
            """, (rs, row) -> new Status(enabled, rs.getLong("pending"), rs.getLong("retrying")));
    }

    record Status(boolean enabled, long pending, long retrying) {}
}
