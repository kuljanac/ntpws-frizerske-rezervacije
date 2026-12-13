package hr.tvz.salon.calendar;

import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;

class CalendarSyncWorker {
    private static final Logger LOG = LoggerFactory.getLogger(CalendarSyncWorker.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final GoogleCalendarClient calendar;

    CalendarSyncWorker(JdbcTemplate jdbc, TransactionTemplate transaction, GoogleCalendarClient calendar) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.calendar = calendar;
    }

    @Scheduled(fixedDelay = 1000)
    public void runNext() {
        transaction.executeWithoutResult(ignored -> {
            Job job = jdbc.query("""
                SELECT appointment_id, attempts FROM google_calendar_queue
                WHERE next_attempt_at <= now()
                ORDER BY next_attempt_at, appointment_id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """, rs -> rs.next() ? new Job(rs.getLong("appointment_id"), rs.getInt("attempts")) : null);
            if (job == null) {
                return;
            }
            // Read the current booking after locking the queue row. Subsequent edits enqueue it again.
            Event event = jdbc.queryForObject("""
                SELECT calendar_event_key, starts_at, ends_at, status IN ('PENDING','CONFIRMED') AS active
                FROM appointments WHERE id = ?
                """, (rs, row) -> new Event(rs.getObject("calendar_event_key", UUID.class),
                    rs.getTimestamp("starts_at").toInstant(), rs.getTimestamp("ends_at").toInstant(),
                    rs.getBoolean("active")), job.id());
            String eventId = "salon" + event.key().toString().replace("-", "");
            String link;
            try {
                link = calendar.sync(job.id(), eventId, event.startsAt(), event.endsAt(), event.active());
            } catch (RuntimeException ex) {
                String error = ex instanceof RestClientResponseException http
                    ? "HTTP " + http.getStatusCode().value() : ex.getClass().getSimpleName();
                LOG.warn("Google Calendar sync failed for booking {} ({}); will retry", job.id(), error);
                int attempts = Math.min(job.attempts() + 1, 16);
                int delay = Math.min(300, 5 << Math.min(6, attempts - 1));
                jdbc.update("""
                    UPDATE google_calendar_queue SET attempts = ?, next_attempt_at = now() + ? * interval '1 second',
                        last_error = ?, last_attempt_at = now()
                    WHERE appointment_id = ?
                    """, attempts, delay, error, job.id());
                return;
            }
            // These columns are outside the sync trigger, so recording the result does not enqueue the booking again.
            jdbc.update("UPDATE appointments SET calendar_synced_at = now(), calendar_event_link = ? WHERE id = ?",
                link, job.id());
            jdbc.update("DELETE FROM google_calendar_queue WHERE appointment_id = ?", job.id());
        });
    }

    private record Job(long id, int attempts) {}
    private record Event(UUID key, Instant startsAt, Instant endsAt, boolean active) {}
}
