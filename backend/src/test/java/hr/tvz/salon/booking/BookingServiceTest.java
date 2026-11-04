package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.BookingRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BookingServiceTest {
    JdbcTemplate jdbc;
    BookingService service;

    @BeforeEach
    void setup() {
        jdbc = mock(JdbcTemplate.class);
        service = new BookingService(jdbc,
            Clock.fixed(Instant.parse("2026-11-01T08:00:00Z"), ZoneOffset.UTC),
            "Europe/Zagreb", 15);
    }

    @Test
    void rejectsInactiveOrMissingEmployeeBeforeInserting() {
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.ResultSetExtractor.class), eq(1L)))
            .thenReturn(null);
        BookingRequest request = new BookingRequest(1L, 2L, "Ana",
            "ana@example.com", null, OffsetDateTime.parse("2026-12-01T10:00:00+01:00"));
        BookingException ex = assertThrows(BookingException.class, () -> service.book(request));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(jdbc, never()).queryForObject(startsWith("INSERT"), eq(Long.class), any());
    }

    @Test
    void rejectsPastDateForAvailabilityWithoutDatabaseAccess() {
        assertEquals(List.of(), service.availableSlots(1L, 2L,
            java.time.LocalDate.parse("2026-10-31")));
        verifyNoInteractions(jdbc);
    }
}
