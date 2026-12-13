package hr.tvz.salon.calendar;

import hr.tvz.salon.booking.BookingService;
import hr.tvz.salon.booking.dto.BookingRequest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CalendarSyncIntegrationTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Zagreb");
    private static final String EVENTS = "https://www.googleapis.com/calendar/v3/calendars/salon-test/events";
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingService bookings;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Clock clock;

    @Test
    void retriesFailedOAuthAndMirrorsCreationChangeAndCancellation() {
        jdbc.update("UPDATE google_calendar_queue SET next_attempt_at = now() + interval '1 day'");
        long employee = jdbc.queryForObject("INSERT INTO employees (display_name) VALUES ('Calendar frizer') RETURNING id", Long.class);
        long service = jdbc.queryForObject("""
            INSERT INTO services (name, duration_minutes, price_eur) VALUES ('Calendar usluga', 30, 12) RETURNING id
            """, Long.class);
        var start = LocalDate.now(clock.withZone(ZONE)).plusDays(2).atTime(10, 0).atZone(ZONE).toOffsetDateTime();
        jdbc.update("INSERT INTO employee_services VALUES (?, ?)", employee, service);
        jdbc.update("INSERT INTO working_hours VALUES (?, ?, TIME '09:00', TIME '17:00')",
            employee, start.getDayOfWeek().getValue());
        var booking = bookings.book(new BookingRequest(employee, service, "Private Contact", "private@example.test", null, start));
        var key = jdbc.queryForObject("SELECT calendar_event_key::text FROM appointments WHERE id = ?", String.class, booking.id());
        var id = "salon" + key.replace("-", "");
        assertEquals(0, attempts(booking.id()));

        var builder = RestClient.builder();
        var mock = MockRestServiceServer.bindTo(builder).build();
        var client = new GoogleCalendarClient(builder.build(), clock, ZONE, "salon-test", "mock-client",
            "mock-secret", "mock-refresh");
        var worker = new CalendarSyncWorker(jdbc, new TransactionTemplate(transactions), client);

        mock.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
            .andExpect(content().string(containsString("grant_type=refresh_token")))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        worker.runNext();
        mock.verify();
        assertEquals(1, attempts(booking.id()));
        assertTrue(jdbc.queryForObject("SELECT next_attempt_at > now() FROM google_calendar_queue WHERE appointment_id = ?",
            Boolean.class, booking.id()));
        assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM appointments WHERE id = ?", String.class, booking.id()));
        assertEquals("HTTP 503", jdbc.queryForObject("SELECT last_error FROM google_calendar_queue WHERE appointment_id = ?",
            String.class, booking.id()));
        assertNull(jdbc.queryForObject("SELECT calendar_synced_at FROM appointments WHERE id = ?", Timestamp.class, booking.id()));

        jdbc.update("UPDATE google_calendar_queue SET next_attempt_at = now() WHERE appointment_id = ?", booking.id());
        mock.reset();
        mock.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess("""
                {"access_token":"mock-access","expires_in":3600}
                """, MediaType.APPLICATION_JSON));
        mock.expect(requestTo(EVENTS + "/" + id)).andExpect(method(HttpMethod.PUT)).andRespond(withResourceNotFound());
        mock.expect(requestTo(EVENTS)).andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer mock-access"))
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.summary").value("Rezervacija #" + booking.id()))
            .andExpect(jsonPath("$.start.dateTime").value(org.hamcrest.Matchers.startsWith(start.toLocalDate() + "T10:00")))
            .andExpect(jsonPath("$.start.timeZone").value("Europe/Zagreb"))
            .andExpect(jsonPath("$.attendees").doesNotExist())
            .andExpect(jsonPath("$.description").doesNotExist())
            .andRespond(withSuccess("{\"id\":\"" + id + "\",\"htmlLink\":\"https://www.google.com/calendar/event?eid=demo\"}",
                MediaType.APPLICATION_JSON));
        worker.runNext();
        mock.verify();
        assertEquals(0, queued(booking.id()));
        assertNotNull(jdbc.queryForObject("SELECT calendar_synced_at FROM appointments WHERE id = ?", Timestamp.class, booking.id()));
        assertEquals("https://www.google.com/calendar/event?eid=demo", jdbc.queryForObject(
            "SELECT calendar_event_link FROM appointments WHERE id = ?", String.class, booking.id()));

        mock.reset();
        Instant moved = start.plusHours(1).toInstant();
        jdbc.update("UPDATE appointments SET starts_at = ?, ends_at = ? WHERE id = ?",
            Timestamp.from(moved), Timestamp.from(moved.plusSeconds(1800)), booking.id());
        mock.expect(requestTo(EVENTS + "/" + id)).andExpect(method(HttpMethod.PUT))
            .andExpect(jsonPath("$.start.dateTime").value(org.hamcrest.Matchers.startsWith(start.toLocalDate() + "T11:00")))
            .andRespond(withSuccess("{\"unexpected\":true}", MediaType.APPLICATION_JSON));
        worker.runNext();
        mock.verify();
        assertEquals(1, attempts(booking.id()));

        jdbc.update("UPDATE google_calendar_queue SET next_attempt_at = now() WHERE appointment_id = ?", booking.id());
        mock.reset();
        mock.expect(requestTo(EVENTS + "/" + id)).andExpect(method(HttpMethod.PUT))
            .andRespond(withSuccess("{\"id\":\"" + id + "\"}", MediaType.APPLICATION_JSON));
        worker.runNext();
        mock.verify();
        assertEquals(0, queued(booking.id()));

        mock.reset();
        jdbc.update("UPDATE appointments SET status = 'CANCELLED' WHERE id = ?", booking.id());
        mock.expect(requestTo(EVENTS + "/" + id)).andExpect(method(HttpMethod.DELETE))
            .andRespond(withStatus(HttpStatus.GONE));
        worker.runNext();
        mock.verify();
        assertEquals(0, queued(booking.id()));
    }

    private int attempts(long id) {
        return jdbc.queryForObject("SELECT attempts FROM google_calendar_queue WHERE appointment_id = ?", Integer.class, id);
    }

    private int queued(long id) {
        return jdbc.queryForObject("SELECT count(*) FROM google_calendar_queue WHERE appointment_id = ?", Integer.class, id);
    }
}
