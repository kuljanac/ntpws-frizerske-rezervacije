package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.BookingRequest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.MediaType;

@SpringBootTest
@AutoConfigureMockMvc
class BookingIntegrationTest {
    @Autowired BookingService bookingService;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder passwordEncoder;

    private Long employeeId;
    private Long serviceId;

    @BeforeEach
    void prepare() {
        employeeId = jdbc.queryForObject(
            "INSERT INTO employees (display_name, active) VALUES ('Test frizer', TRUE) RETURNING id",
            Long.class);
        serviceId = jdbc.queryForObject(
            "INSERT INTO services (name, duration_minutes, price_eur, active) " +
            "VALUES ('Test sisanje', 30, 15.00, TRUE) RETURNING id",
            Long.class);
        jdbc.update("INSERT INTO employee_services (employee_id, service_id) VALUES (?, ?)",
                    employeeId, serviceId);
        for (int day = 1; day <= 7; day++) {
            jdbc.update("INSERT INTO working_hours (employee_id, iso_day, start_time, end_time) " +
                        "VALUES (?, ?, TIME '09:00', TIME '17:00')", employeeId, day);
        }
    }

    @Test
    void simultaneousRequestsForSameEmployeeCanCreateOnlyOneBooking() throws Exception {
        var zone = ZoneId.of("Europe/Zagreb");
        LocalDate day = LocalDate.now(zone).plusDays(7);
        var start = day.atTime(10, 0).atZone(zone).toOffsetDateTime();
        BookingRequest requestA = new BookingRequest(employeeId, serviceId,
            "Ana Test", "ana@example.com", null, start);
        BookingRequest requestB = new BookingRequest(employeeId, serviceId,
            "Marko Test", "marko@example.com", null, start);

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> a = () -> tryBooking(go, requestA);
            Callable<Boolean> b = () -> tryBooking(go, requestB);
            Future<Boolean> first = executor.submit(a);
            Future<Boolean> second = executor.submit(b);
            go.countDown();
            int successful = (first.get(20, TimeUnit.SECONDS) ? 1 : 0)
                           + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successful, "Only one concurrent booking may succeed");
            Integer saved = jdbc.queryForObject(
                "SELECT COUNT(*) FROM appointments WHERE employee_id = ? AND status = 'CONFIRMED'",
                Integer.class, employeeId);
            assertEquals(1, saved);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean tryBooking(CountDownLatch go, BookingRequest request) throws Exception {
        go.await();
        try {
            bookingService.book(request);
            return true;
        } catch (BookingException ex) {
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            return false;
        }
    }

    @Test
    void onlyAdministratorCanAccessAdminApi() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String customer = "customer-" + suffix + "@example.com";
        String admin = "admin-" + suffix + "@example.com";
        String password = "test-password-not-for-production";
        jdbc.update(
            "INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'CUSTOMER')",
            customer, passwordEncoder.encode(password));
        jdbc.update(
            "INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'ADMIN')",
            admin, passwordEncoder.encode(password));

        mvc.perform(get("/api/admin/bookings"))
           .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/admin/bookings").with(httpBasic(customer, password)))
           .andExpect(status().isForbidden());

        mvc.perform(get("/api/admin/bookings").with(httpBasic(admin, password)))
           .andExpect(status().isOk());

        mvc.perform(get("/api/auth/me").with(httpBasic(customer, password)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.role").value("CUSTOMER"));

        mvc.perform(get("/api/services"))
           .andExpect(status().isOk());
    }

    @Test
    void administratorCanChangeHoursAndCancelBooking() throws Exception {
        String admin = "manager-" + System.nanoTime() + "@example.com";
        String password = "test-admin-password-12345";
        jdbc.update("INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'ADMIN')",
                    admin, passwordEncoder.encode(password));

        var zone = ZoneId.of("Europe/Zagreb");
        LocalDate day = LocalDate.now(zone).plusDays(7);
        int weekday = day.getDayOfWeek().getValue();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
               .put("/api/admin/employees/" + employeeId + "/hours/" + weekday)
               .with(httpBasic(admin, password))
               .contentType(MediaType.APPLICATION_JSON)
               .content("""
                   {"startTime":"08:00","endTime":"18:00"}
                   """))
           .andExpect(status().isOk());

        var startTime = day.atTime(10, 0).atZone(zone).toOffsetDateTime();
        String bookingJson = """
            {"employeeId":%d,"serviceId":%d,"customerName":"Ana Test",
             "customerEmail":"ana@example.com","startsAt":"%s"}
            """.formatted(employeeId, serviceId, startTime);

        mvc.perform(post("/api/bookings")
              .contentType(MediaType.APPLICATION_JSON)
              .content(bookingJson))
           .andExpect(status().isCreated());

        Long id = jdbc.queryForObject(
            "SELECT id FROM appointments WHERE employee_id = ? ORDER BY id DESC LIMIT 1",
            Long.class, employeeId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/admin/bookings/" + id + "/cancel")
                .with(httpBasic(admin, password)))
           .andExpect(status().isOk());

        assertEquals("CANCELLED",
            jdbc.queryForObject("SELECT status FROM appointments WHERE id = ?", String.class, id));
    }

    @Test
    void publicRegistrationCannotSetAdminRole() throws Exception {
        String email = "new-" + System.nanoTime() + "@example.com";
        mvc.perform(post("/api/auth/register")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"email\":\"" + email + "\",\"password\":\"long-test-password-123\",\"role\":\"ADMIN\"}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.role").value("CUSTOMER"));

        String role = jdbc.queryForObject("SELECT role FROM app_users WHERE email = ?", String.class, email);
        assertEquals("CUSTOMER", role);
    }
    @Test
    void absenceBlocksAvailabilityAndBookingUntilRemoved() throws Exception {
        String admin = "absence-admin-" + System.nanoTime() + "@example.com";
        String password = "test-admin-password-12345";
        jdbc.update("INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'ADMIN')",
                    admin, passwordEncoder.encode(password));
        var zone = ZoneId.of("Europe/Zagreb");
        LocalDate day = LocalDate.now(zone).plusDays(9);
        var start = day.atTime(10, 0).atZone(zone).toOffsetDateTime();
        var end = day.atTime(11, 0).atZone(zone).toOffsetDateTime();
        String absenceJson = """
            {"employeeId":%d,"startsAt":"%s","endsAt":"%s","reason":"Godišnji odmor"}
            """.formatted(employeeId, start, end);
        mvc.perform(post("/api/admin/absences")
              .with(httpBasic(admin, password))
              .contentType(MediaType.APPLICATION_JSON).content(absenceJson))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.id").isNumber());

        assertFalse(bookingService.availableSlots(employeeId, serviceId, day).stream()
            .anyMatch(slot -> slot.startsAt().toInstant().equals(start.toInstant())));
        String bookingJson = """
            {"employeeId":%d,"serviceId":%d,"customerName":"Ana Test",
             "customerEmail":"ana@example.com","startsAt":"%s"}
            """.formatted(employeeId, serviceId, start);
        mvc.perform(post("/api/bookings")
              .contentType(MediaType.APPLICATION_JSON).content(bookingJson))
           .andExpect(status().isConflict());

        Long id = jdbc.queryForObject(
            "SELECT id FROM employee_absences WHERE employee_id = ? ORDER BY id DESC LIMIT 1",
            Long.class, employeeId);
        mvc.perform(get("/api/admin/absences").with(httpBasic(admin, password))
              .param("employeeId", employeeId.toString()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
              .delete("/api/admin/absences/" + id).with(httpBasic(admin, password)))
           .andExpect(status().isOk());
        mvc.perform(post("/api/bookings")
              .contentType(MediaType.APPLICATION_JSON).content(bookingJson))
           .andExpect(status().isCreated());
    }

    @Test
    void absenceCreationRejectsExistingReservationsAndUnauthenticatedAdminReads() throws Exception {
        String admin = "absence-manager-" + System.nanoTime() + "@example.com";
        String password = "test-admin-password-12345";
        jdbc.update("INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, 'ADMIN')",
                    admin, passwordEncoder.encode(password));
        var zone = ZoneId.of("Europe/Zagreb");
        LocalDate day = LocalDate.now(zone).plusDays(10);
        var start = day.atTime(10, 0).atZone(zone).toOffsetDateTime();
        var end = day.atTime(11, 0).atZone(zone).toOffsetDateTime();
        bookingService.book(new BookingRequest(employeeId, serviceId,
            "Existing booking", "existing@example.com", null, start));
        String absenceJson = """
            {"employeeId":%d,"startsAt":"%s","endsAt":"%s"}
            """.formatted(employeeId, start, end);

        mvc.perform(get("/api/admin/services")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/employee-services")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/working-hours").with(httpBasic(admin, password)))
           .andExpect(status().isOk());
        mvc.perform(get("/api/admin/employees").with(httpBasic(admin, password)))
           .andExpect(status().isOk());
        mvc.perform(post("/api/admin/absences")
              .with(httpBasic(admin, password))
              .contentType(MediaType.APPLICATION_JSON).content(absenceJson))
           .andExpect(status().isConflict());
    }

}
