package hr.tvz.salon.admin;

import hr.tvz.salon.booking.BookingException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Izmjene kataloga, rasporeda i rezervacija u administraciji ({@code /api/admin/**}, samo ADMIN prema
 * {@code SecurityConfig}); čitanje istih podataka je u {@link AdminCatalogController}. Upiti idu izravno
 * kroz {@link JdbcTemplate}. Usluge i frizeri se ne brišu nego deaktiviraju ({@code active = FALSE}), pa
 * postojeće rezervacije zadržavaju svoje podatke, a javni dio ih više ne nudi.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final JdbcTemplate jdbc;

    public AdminController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/services")
    public ResponseEntity<Created> createService(@Valid @RequestBody ServiceInput input) {
        Long id = jdbc.queryForObject(
            "INSERT INTO services (name, description, duration_minutes, price_eur, active) " +
            "VALUES (?, ?, ?, ?, TRUE) RETURNING id", Long.class,
            input.name().trim(), input.description(), input.durationMinutes(), input.priceEur()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(new Created(id));
    }

    @PutMapping("/services/{id}")
    public void updateService(@PathVariable long id, @Valid @RequestBody ServiceInput input) {
        int updated = jdbc.update(
            "UPDATE services SET name = ?, description = ?, duration_minutes = ?, price_eur = ? WHERE id = ?",
            input.name().trim(), input.description(), input.durationMinutes(), input.priceEur(), id);
        requireUpdated(updated);
    }

    @DeleteMapping("/services/{id}")
    public void deactivateService(@PathVariable long id) {
        requireUpdated(jdbc.update("UPDATE services SET active = FALSE WHERE id = ?", id));
    }

    @PostMapping("/employees")
    public ResponseEntity<Created> createEmployee(@Valid @RequestBody EmployeeInput input) {
        Long id = jdbc.queryForObject(
            "INSERT INTO employees (display_name, active) VALUES (?, TRUE) RETURNING id",
            Long.class, input.displayName().trim()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(new Created(id));
    }

    @PutMapping("/employees/{id}")
    public void updateEmployee(@PathVariable long id, @Valid @RequestBody EmployeeInput input) {
        requireUpdated(jdbc.update("UPDATE employees SET display_name = ? WHERE id = ?",
                                   input.displayName().trim(), id));
    }

    @DeleteMapping("/employees/{id}")
    public void deactivateEmployee(@PathVariable long id) {
        requireUpdated(jdbc.update("UPDATE employees SET active = FALSE WHERE id = ?", id));
    }

    @PostMapping("/employees/{employeeId}/services/{serviceId}")
    @Transactional
    public void assignService(@PathVariable long employeeId, @PathVariable long serviceId) {
        try {
            int inserted = jdbc.update(
                "INSERT INTO employee_services (employee_id, service_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                employeeId, serviceId);
            if (inserted == 0) {
                // Repeating an existing assignment is idempotent.
                return;
            }
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.djelatnik_ili_usluga_ne_postoje");
        }
    }

    /**
     * Uklanja dodjelu usluge frizeru. Rezervacije upućuju na par (frizer, usluga) stranim ključem, pa se
     * dodjela koja se koristi u rezervacijama ne može ukloniti (409).
     */
    @DeleteMapping("/employees/{employeeId}/services/{serviceId}")
    public void unassignService(@PathVariable long employeeId, @PathVariable long serviceId) {
        try {
            jdbc.update("DELETE FROM employee_services WHERE employee_id = ? AND service_id = ?",
                        employeeId, serviceId);
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "error.dodjela_se_koristi_u_postojecim_rezervacijama");
        }
    }

    /**
     * Radno vrijeme frizera za jedan dan u tjednu (1 = ponedjeljak … 7 = nedjelja). Postojeći zapis za taj
     * dan se prepisuje ({@code ON CONFLICT ... DO UPDATE}), pa je PUT idempotentan.
     */
    @PutMapping("/employees/{employeeId}/hours/{day}")
    public void setHours(@PathVariable long employeeId, @PathVariable int day,
                         @Valid @RequestBody HoursInput input) {
        if (day < 1 || day > 7 || !input.startTime().isBefore(input.endTime())) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.neispravno_radno_vrijeme");
        }
        try {
            jdbc.update(
                "INSERT INTO working_hours (employee_id, iso_day, start_time, end_time) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (employee_id, iso_day) DO UPDATE " +
                "SET start_time = EXCLUDED.start_time, end_time = EXCLUDED.end_time",
                employeeId, day, input.startTime(), input.endTime());
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.djelatnik_ne_postoji");
        }
    }

    @DeleteMapping("/employees/{employeeId}/hours/{day}")
    public void deleteHours(@PathVariable long employeeId, @PathVariable int day) {
        if (day < 1 || day > 7) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.neispravan_dan");
        }
        jdbc.update("DELETE FROM working_hours WHERE employee_id = ? AND iso_day = ?",
                    employeeId, day);
    }

    /**
     * Zadnjih 100 rezervacija po početku termina, s podacima klijenta i stanjem Google Calendara.
     * {@code calendarPending} je true dok rezervacija čeka u redu {@code google_calendar_queue} (LEFT JOIN).
     */
    @GetMapping("/bookings")
    public List<AdminBooking> bookings() {
        return jdbc.query(
            "SELECT a.id, employee_id, service_id, customer_name, customer_email, starts_at, ends_at, status, " +
            "calendar_synced_at, calendar_event_link, q.appointment_id IS NOT NULL AS calendar_pending " +
            "FROM appointments a LEFT JOIN google_calendar_queue q ON q.appointment_id = a.id " +
            "ORDER BY starts_at DESC LIMIT 100",
            (rs, row) -> new AdminBooking(
                rs.getLong("id"), rs.getLong("employee_id"), rs.getLong("service_id"),
                rs.getString("customer_name"), rs.getString("customer_email"),
                rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant(), rs.getString("status"),
                rs.getTimestamp("calendar_synced_at") == null ? null : rs.getTimestamp("calendar_synced_at").toInstant(),
                rs.getString("calendar_event_link"), rs.getBoolean("calendar_pending"))
        );
    }

    /**
     * Otkazuje samo aktivnu rezervaciju (PENDING ili CONFIRMED), inače 409. Promjena statusa preko okidača
     * stavlja rezervaciju u red, a radnik zatim briše događaj iz Google Calendara.
     */
    @PutMapping("/bookings/{id}/cancel")
    public void cancelBooking(@PathVariable long id) {
        int updated = jdbc.update(
            "UPDATE appointments SET status = 'CANCELLED' " +
            "WHERE id = ? AND status IN ('PENDING','CONFIRMED')", id);
        if (updated == 0) {
            throw new BookingException(HttpStatus.CONFLICT, "error.rezervacija_ne_postoji_ili_nije_aktivna");
        }
    }

    private void requireUpdated(int rows) {
        if (rows == 0) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.resurs_nije_pronaden");
        }
    }

    // JSON oblici zahtjeva i odgovora; ograničenja se provjeravaju zbog @Valid (neispravno daje 400).
    public record ServiceInput(@NotBlank @Size(max = 160) String name,
                               @Size(max = 500) String description,
                               @Min(5) @Max(720) int durationMinutes,
                               @NotNull @DecimalMin("0.00") BigDecimal priceEur) {}
    public record EmployeeInput(@NotBlank @Size(max = 160) String displayName) {}
    public record HoursInput(@NotNull LocalTime startTime, @NotNull LocalTime endTime) {}
    public record Created(Long id) {}
    public record AdminBooking(Long id, Long employeeId, Long serviceId,
                               String customerName, String customerEmail,
                               java.time.Instant startsAt, java.time.Instant endsAt,
                               String status, java.time.Instant calendarSyncedAt,
                               String calendarEventLink, boolean calendarPending) {}
}
