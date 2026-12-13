package hr.tvz.salon.calendar;

import hr.tvz.salon.booking.BookingService;
import hr.tvz.salon.booking.dto.BookingRequest;
import java.io.InterruptedIOException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@SpringBootTest
class CalendarSyncConcurrencyTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Zagreb");
    private static final String EVENTS = "https://www.googleapis.com/calendar/v3/calendars/salon-test/events";
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingService bookings;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Clock clock;

    @Test
    void cancellingWhileTheEventIsBeingSavedWaitsInsteadOfDeadlocking() throws Exception {
        long employee = jdbc.queryForObject("INSERT INTO employees (display_name) VALUES ('Zakljucavanje frizer') RETURNING id", Long.class);
        long service = jdbc.queryForObject("""
            INSERT INTO services (name, duration_minutes, price_eur) VALUES ('Zakljucavanje usluga', 30, 12) RETURNING id
            """, Long.class);
        var start = LocalDate.now(clock.withZone(ZONE)).plusDays(4).atTime(12, 0).atZone(ZONE).toOffsetDateTime();
        jdbc.update("INSERT INTO employee_services VALUES (?, ?)", employee, service);
        jdbc.update("INSERT INTO working_hours VALUES (?, ?, TIME '09:00', TIME '17:00')",
            employee, start.getDayOfWeek().getValue());
        var booking = bookings.book(new BookingRequest(employee, service, "Istodobni Gost", "istodobni@example.test", null, start));
        jdbc.update("UPDATE google_calendar_queue SET next_attempt_at = now() + interval '1 day' WHERE appointment_id <> ?",
            booking.id());
        var id = "salon" + jdbc.queryForObject("SELECT calendar_event_key::text FROM appointments WHERE id = ?",
            String.class, booking.id()).replace("-", "");

        var calling = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var builder = RestClient.builder();
        var mock = MockRestServiceServer.bindTo(builder).build();
        mock.expect(requestTo("https://oauth2.googleapis.com/token"))
            .andRespond(withSuccess("{\"access_token\":\"mock-access\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        mock.expect(requestTo(EVENTS + "/" + id)).andExpect(method(HttpMethod.PUT)).andRespond(request -> {
            calling.countDown();
            try {
                assertTrue(release.await(15, TimeUnit.SECONDS));
            } catch (InterruptedException ex) {
                throw new InterruptedIOException();
            }
            return withSuccess("{\"id\":\"" + id + "\",\"htmlLink\":\"https://www.google.com/calendar/event?eid=lock\"}",
                MediaType.APPLICATION_JSON).createResponse(request);
        });
        var worker = new CalendarSyncWorker(jdbc, new TransactionTemplate(transactions),
            new GoogleCalendarClient(builder.build(), clock, ZONE, "salon-test", "mock-client", "mock-secret", "mock-refresh"));

        var executor = Executors.newFixedThreadPool(2);
        try {
            var sync = executor.submit(worker::runNext);
            assertTrue(calling.await(15, TimeUnit.SECONDS));
            var cancel = executor.submit(() -> jdbc.update("UPDATE appointments SET status = 'CANCELLED' WHERE id = ?",
                booking.id()));
            while (jdbc.queryForObject("""
                SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'
                """, Integer.class) == 0) {
                assertFalse(cancel.isDone(), "Otkazivanje mora pričekati radnika koji upravo sprema događaj");
                Thread.onSpinWait();
            }
            release.countDown();
            sync.get(15, TimeUnit.SECONDS);
            assertEquals(1, cancel.get(15, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        mock.verify();
        assertEquals("CANCELLED", jdbc.queryForObject("SELECT status FROM appointments WHERE id = ?", String.class, booking.id()));
        assertNotNull(jdbc.queryForObject("SELECT calendar_synced_at FROM appointments WHERE id = ?", Timestamp.class, booking.id()));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM google_calendar_queue WHERE appointment_id = ?",
            Integer.class, booking.id()), "Otkazivanje se ponovno stavlja u red za brisanje događaja");
    }
}
