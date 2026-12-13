package hr.tvz.salon.calendar;

import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;

/**
 * Pozadinski radnik koji promjene rezervacija iz reda {@code google_calendar_queue} prenosi u Google
 * Calendar. Red puni okidač baze u istoj transakciji u kojoj se rezervacija upisuje, mijenja ili otkazuje,
 * pa se promjena ne gubi ni kad Google nije dostupan. HTTP zahtjev za rezervaciju nikad ne poziva Google
 * izravno; to radi samo ovaj radnik. Bean ga kreira {@link GoogleCalendarConfiguration}.
 */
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

    /**
     * Obrađuje jedan zapis iz reda, sekundu nakon završetka prethodnog kruga ({@code fixedDelay}).
     * Sve se izvodi u jednoj transakciji ({@link TransactionTemplate}):
     * <ol>
     *   <li>uzima najstariji dospjeli zapis uz {@code FOR UPDATE SKIP LOCKED}: zaključani zapis se
     *       preskače, pa isti zapis ne mogu istodobno obraditi dva radnika;</li>
     *   <li>zaključava rezervaciju ({@code FOR NO KEY UPDATE SKIP LOCKED}), a rezervaciju koja se upravo
     *       mijenja preskače (razlog je u komentaru ispod);</li>
     *   <li>aktivnu rezervaciju kreira ili ažurira u kalendaru, a otkazanu briše;</li>
     *   <li>uspjeh: uz rezervaciju sprema poveznicu i vrijeme sinkronizacije, a zapis briše iz reda;</li>
     *   <li>neuspjeh: zapis ostaje u redu s porukom pogreške, a novi pokušaj slijedi nakon 5, 10, 20, 40,
     *       80 i 160 s, zatim svakih 300 s (5 minuta).</li>
     * </ol>
     */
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
            // Lock the booking now: edits lock it before their trigger touches the queue row we hold, so waiting
            // for it later would deadlock. A booking that is being edited is skipped; the edit enqueues it again.
            Event event = jdbc.query("""
                SELECT calendar_event_key, starts_at, ends_at, status IN ('PENDING','CONFIRMED') AS active
                FROM appointments WHERE id = ? FOR NO KEY UPDATE SKIP LOCKED
                """, rs -> rs.next() ? new Event(rs.getObject("calendar_event_key", UUID.class),
                    rs.getTimestamp("starts_at").toInstant(), rs.getTimestamp("ends_at").toInstant(),
                    rs.getBoolean("active")) : null, job.id());
            if (event == null) {
                return;
            }
            // Stabilan ID događaja iz calendar_event_key: ponovni pokušaj ažurira isti događaj umjesto da stvori
            // novi. Google u ID-u dopušta samo mala slova a-v i znamenke, zato se crtice UUID-a uklanjaju.
            String eventId = "salon" + event.key().toString().replace("-", "");
            String link;
            try {
                link = calendar.sync(job.id(), eventId, event.startsAt(), event.endsAt(), event.active());
            } catch (RuntimeException ex) {
                // U bazu i log ide samo HTTP status ili ime iznimke, bez tijela odgovora i bez tajni.
                String error = ex instanceof RestClientResponseException http
                    ? "HTTP " + http.getStatusCode().value() : ex.getClass().getSimpleName();
                LOG.warn("Google Calendar sync failed for booking {} ({}); will retry", job.id(), error);
                int attempts = Math.min(job.attempts() + 1, 16);
                // Eksponencijalni razmak: 5 << n znači 5 · 2^n sekundi (5, 10, 20, 40...), najviše 300 s.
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
