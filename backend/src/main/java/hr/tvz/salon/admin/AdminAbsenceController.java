package hr.tvz.salon.admin;

import hr.tvz.salon.booking.BookingException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN-managed time off. An employee row lock serializes this operation
 * with BookingService.book, so a new booking cannot slip into a blocked period.
 *
 * <p>Odsutnosti frizera (npr. godišnji odmor) blokiraju njegove termine. Unos se izvodi u transakciji:
 * zaključava redak frizera ({@code FOR UPDATE}) isto kao nova rezervacija, a razdoblje u kojem već postoje
 * aktivne rezervacije odbija (409), jer ih administrator mora prvo otkazati. Razdoblje mora završiti nakon
 * početka i trajati najviše 366 dana.
 */
@RestController
@Validated
@RequestMapping("/api/admin/absences")
public class AdminAbsenceController {
    private final JdbcTemplate jdbc;

    public AdminAbsenceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<AbsenceRow> list(@RequestParam(required = false) @Positive Long employeeId) {
        String select = "SELECT id, employee_id, starts_at, ends_at, reason FROM employee_absences ";
        String order = " ORDER BY starts_at, id LIMIT 1000";
        var mapper = (org.springframework.jdbc.core.RowMapper<AbsenceRow>) (rs, i) ->
            new AbsenceRow(rs.getLong("id"), rs.getLong("employee_id"),
                rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant(), rs.getString("reason"));
        if (employeeId == null) {
            return jdbc.query(select + order, mapper);
        }
        return jdbc.query(select + "WHERE employee_id = ?" + order, mapper, employeeId);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Created> create(@Valid @RequestBody AbsenceInput input) {
        Instant start = input.startsAt().toInstant();
        Instant end = input.endsAt().toInstant();
        if (!start.isBefore(end) || end.isAfter(start.plus(366, ChronoUnit.DAYS))) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.neispravan_raspon_odsutnosti");
        }

        Boolean active = jdbc.query(
            "SELECT active FROM employees WHERE id = ? FOR UPDATE",
            rs -> rs.next() ? rs.getBoolean("active") : null,
            input.employeeId()
        );
        if (!Boolean.TRUE.equals(active)) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.aktivan_djelatnik_nije_pronaden");
        }

        Integer conflicts = jdbc.queryForObject(
            "SELECT COUNT(*) FROM appointments WHERE employee_id = ? " +
            "AND status IN ('PENDING','CONFIRMED') AND starts_at < ? AND ends_at > ?",
            Integer.class, input.employeeId(), Timestamp.from(end), Timestamp.from(start)
        );
        if (conflicts != null && conflicts > 0) {
            throw new BookingException(HttpStatus.CONFLICT,
                "error.prvo_otkazite_postojece_rezervacije_u_tom_razdoblju");
        }

        String reason = input.reason() == null || input.reason().isBlank()
            ? null : input.reason().trim();
        Long id = jdbc.queryForObject(
            "INSERT INTO employee_absences (employee_id, starts_at, ends_at, reason) " +
            "VALUES (?, ?, ?, ?) RETURNING id",
            Long.class, input.employeeId(), Timestamp.from(start), Timestamp.from(end), reason
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(new Created(id));
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable @Positive long id) {
        if (jdbc.update("DELETE FROM employee_absences WHERE id = ?", id) == 0) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.odsutnost_nije_pronadena");
        }
    }

    // JSON oblici zahtjeva i odgovora; vremena s pomakom (OffsetDateTime) pretvaraju se u Instant.
    public record AbsenceInput(@NotNull @Positive Long employeeId,
                               @NotNull OffsetDateTime startsAt,
                               @NotNull OffsetDateTime endsAt,
                               @Size(max = 250) String reason) {}

    public record AbsenceRow(Long id, Long employeeId, Instant startsAt,
                             Instant endsAt, String reason) {}

    public record Created(Long id) {}
}
