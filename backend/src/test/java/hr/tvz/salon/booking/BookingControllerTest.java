package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.BookingResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookingController.class)
@AutoConfigureMockMvc(addFilters = false)
class BookingControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean BookingService service;
    @MockitoBean JdbcTemplate jdbc;

    @Test
    void servicesArePublic() throws Exception {
        when(service.services()).thenReturn(List.of());
        mvc.perform(get("/api/services"))
           .andExpect(status().isOk())
           .andExpect(content().json("[]"));
    }

    @Test
    void rejectsInvalidBookingRequest() throws Exception {
        when(jdbc.queryForObject("SELECT text_value FROM site_text WHERE text_key = ?",
            String.class, "error.neispravan_zahtjev")).thenReturn("Provjerite zahtjev");
        mvc.perform(post("/api/bookings")
              .contentType(MediaType.APPLICATION_JSON)
              .content("""
                   {"employeeId":1,"serviceId":1,"customerName":"","customerEmail":"invalid",
                    "startsAt":"2026-12-01T10:00:00+01:00"}
                   """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Provjerite zahtjev"));
    }

    @Test
    void rejectsMalformedAvailabilityDate() throws Exception {
        mvc.perform(get("/api/availability")
              .param("employeeId", "1").param("serviceId", "1").param("date", "invalid"))
           .andExpect(status().isBadRequest());
    }

    @Test
    void bookingSuccessReturnsCreated() throws Exception {
        when(service.book(any())).thenReturn(new BookingResponse(
                42L, 1L, 2L,
                Instant.parse("2026-12-01T09:00:00Z"),
                Instant.parse("2026-12-01T09:30:00Z"), "CONFIRMED"));
        mvc.perform(post("/api/bookings")
              .contentType(MediaType.APPLICATION_JSON)
              .content("""
                   {"employeeId":1,"serviceId":2,"customerName":"Ana Anic",
                    "customerEmail":"ana@example.com","startsAt":"2026-12-01T10:00:00+01:00"}
                   """))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("CONFIRMED"))
           .andExpect(jsonPath("$.id").value(42));
    }
}
