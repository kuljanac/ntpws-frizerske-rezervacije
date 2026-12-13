package hr.tvz.salon.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import hr.tvz.salon.booking.dto.BookingRequest;
import hr.tvz.salon.booking.dto.BookingResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BookingManagementIntegrationTest {
    private static final ZoneId ZAGREB = ZoneId.of("Europe/Zagreb");
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingService bookingService;
    @Autowired BookingManagementService management;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Clock clock;
    private long employee;
    private long service;
    private LocalDate date;

    @BeforeEach
    void prepare() {
        employee = jdbc.queryForObject("INSERT INTO employees (display_name) VALUES ('Token frizer') RETURNING id", Long.class);
        service = jdbc.queryForObject("""
            INSERT INTO services (name, duration_minutes, price_eur) VALUES ('Token usluga', 30, 20) RETURNING id
            """, Long.class);
        jdbc.update("INSERT INTO employee_services VALUES (?, ?)", employee, service);
        date = LocalDate.now(clock.withZone(ZAGREB)).plusDays(5);
        jdbc.update("INSERT INTO working_hours VALUES (?, ?, TIME '09:00', TIME '17:00')",
            employee, date.getDayOfWeek().getValue());
    }

    @Test
    void bookingIssuesOpaqueExpiringTokenAndManageDoesNotReturnContacts() throws Exception {
        Instant startsAt = time(10, 0).toInstant();
        String response = mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request(10, 0))))
            .andExpect(status().isCreated())
            .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
            .andExpect(jsonPath("$.manageToken").isString())
            .andReturn().getResponse().getContentAsString();
        BookingResponse booking = json.readValue(response, BookingResponse.class);
        assertEquals(startsAt, booking.manageTokenExpiresAt());
        assertTrue(booking.manageToken().matches(BookingToken.FORMAT));
        assertArrayEquals(BookingToken.hash(booking.manageToken()), jdbc.queryForObject(
            "SELECT manage_token_hash FROM appointments WHERE id = ?", byte[].class, booking.id()));
        mvc.perform(post("/api/bookings/manage").contentType(MediaType.APPLICATION_JSON)
                .content(payload(booking.manageToken())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(booking.id()))
            .andExpect(jsonPath("$.serviceName").value("Token usluga"))
            .andExpect(jsonPath("$.customerEmail").doesNotExist())
            .andExpect(jsonPath("$.customerName").doesNotExist())
            .andExpect(jsonPath("$.manageToken").doesNotExist());
    }

    @Test
    void refusesUnknownMalformedAndExpiredTokensWithoutMutatingBooking() throws Exception {
        BookingResponse booking = bookingService.book(request(10, 0));
        mvc.perform(post("/api/bookings/manage/cancel").contentType(MediaType.APPLICATION_JSON)
            .content(payload("A".repeat(43)))).andExpect(status().isNotFound());
        mvc.perform(post("/api/bookings/manage").contentType(MediaType.APPLICATION_JSON)
            .content(payload("invalid"))).andExpect(status().isBadRequest());

        jdbc.update("UPDATE appointments SET manage_token_expires_at = now() - interval '1 second' WHERE id = ?", booking.id());
        mvc.perform(post("/api/bookings/manage/cancel").contentType(MediaType.APPLICATION_JSON)
            .content(payload(booking.manageToken()))).andExpect(status().isGone());
        mvc.perform(post("/api/bookings/manage/reschedule").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", booking.manageToken(), "startsAt", time(11, 0)))))
            .andExpect(status().isGone());
        assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM appointments WHERE id = ?", String.class, booking.id()));
    }

    @Test
    void movesToOverlappingOwnSlotAndCancelsButRejectsConflictAndOffGridTime() throws Exception {
        BookingResponse booking = bookingService.book(request(10, 0));
        bookingService.book(request(11, 0));
        String token = booking.manageToken();
        Instant next = time(10, 15).toInstant();
        assertFalse(bookingService.availableSlots(employee, service, date).stream()
            .anyMatch(slot -> slot.startsAt().toInstant().equals(next)));
        assertTrue(management.availableSlots(token, date).stream()
            .anyMatch(slot -> slot.startsAt().toInstant().equals(next)));
        assertEquals(HttpStatus.CONFLICT,
            assertThrows(BookingException.class, () -> management.reschedule(token, time(11, 0).toInstant())).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
            assertThrows(BookingException.class, () -> management.reschedule(token, time(12, 1).toInstant())).getStatus());
        jdbc.update("INSERT INTO employee_absences (employee_id, starts_at, ends_at) VALUES (?, ?, ?)",
            employee, Timestamp.from(time(13, 0).toInstant()), Timestamp.from(time(14, 0).toInstant()));
        assertEquals(HttpStatus.CONFLICT,
            assertThrows(BookingException.class, () -> management.reschedule(token, time(13, 0).toInstant())).getStatus());

        mvc.perform(post("/api/bookings/manage/reschedule").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", token, "startsAt", time(10, 15)))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(booking.id()))
            .andExpect(jsonPath("$.startsAt").value(next.toString()));
        assertEquals(next, management.get(token).startsAt());
        assertEquals(booking.manageTokenExpiresAt(), management.get(token).expiresAt());
        mvc.perform(post("/api/bookings/manage/cancel").contentType(MediaType.APPLICATION_JSON)
            .content(payload(token))).andExpect(status().isNoContent());
        mvc.perform(post("/api/bookings/manage").contentType(MediaType.APPLICATION_JSON)
            .content(payload(token))).andExpect(status().isGone());
        assertTrue(bookingService.availableSlots(employee, service, date).stream()
            .anyMatch(slot -> slot.startsAt().toInstant().equals(next)));
    }

    @Test
    void expiryIsCappedAtSevenDaysAndCanOnlyShorten() {
        date = date.plusWeeks(1);
        Instant beforeBooking = clock.instant();
        BookingResponse booking = bookingService.book(request(10, 0));
        Instant afterBooking = clock.instant();
        assertFalse(booking.manageTokenExpiresAt().isBefore(beforeBooking.plusSeconds(7 * 86400)));
        assertFalse(booking.manageTokenExpiresAt().isAfter(afterBooking.plusSeconds(7 * 86400)));

        date = date.minusWeeks(1);
        Instant earlier = time(10, 0).toInstant();
        assertEquals(earlier, management.reschedule(booking.manageToken(), earlier).expiresAt());
        date = date.plusWeeks(1);
        assertEquals(earlier, management.reschedule(booking.manageToken(), time(11, 0).toInstant()).expiresAt());
    }

    @Test
    void simultaneousMoveAndNewBookingCanClaimSlotOnlyOnce() throws Exception {
        BookingResponse original = bookingService.book(request(10, 0));
        var start = time(13, 0).toInstant();
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var move = executor.submit(() -> attempt(gate, () -> management.reschedule(original.manageToken(), start)));
            var book = executor.submit(() -> attempt(gate, () -> bookingService.book(request(13, 0))));
            gate.countDown();
            assertNotEquals(move.get(15, TimeUnit.SECONDS), book.get(15, TimeUnit.SECONDS));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM appointments WHERE employee_id = ? AND starts_at = ? AND status = 'CONFIRMED'
                """, Integer.class, employee, Timestamp.from(start)));
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attempt(CountDownLatch gate, Callable<?> operation) throws Exception {
        gate.await();
        try {
            operation.call();
            return true;
        } catch (BookingException error) {
            assertEquals(HttpStatus.CONFLICT, error.getStatus());
            return false;
        }
    }

    private String payload(String token) throws Exception {
        return json.writeValueAsString(Map.of("token", token));
    }

    private OffsetDateTime time(int hour, int minute) {
        return date.atTime(hour, minute).atZone(ZAGREB).toOffsetDateTime();
    }

    private BookingRequest request(int hour, int minute) {
        return new BookingRequest(employee, service, "Test Gost", "guest@example.test", null, time(hour, minute));
    }
}
