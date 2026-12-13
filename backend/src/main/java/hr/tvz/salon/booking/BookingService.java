package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.BookingRequest;
import hr.tvz.salon.booking.dto.BookingResponse;
import hr.tvz.salon.booking.dto.SlotResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ZoneId zone;
    private final int slotInterval;

    public BookingService(JdbcTemplate jdbc, Clock clock,
                          @Value("${salon.time-zone:Europe/Zagreb}") String zoneId,
                          @Value("${salon.slot-interval-minutes:15}") int slotInterval) {
        if (slotInterval < 1 || slotInterval > 60) {
            throw new IllegalArgumentException("Slot interval must be between 1 and 60 minutes");
        }
        this.jdbc = jdbc;
        this.clock = clock;
        this.zone = ZoneId.of(zoneId);
        this.slotInterval = slotInterval;
    }

    public List<ServiceDto> services() {
        return jdbc.query(
            "SELECT id, name, description, duration_minutes, price_eur FROM services WHERE active = TRUE ORDER BY name, id",
            (rs, row) -> new ServiceDto(rs.getLong("id"), rs.getString("name"),
                rs.getString("description"), rs.getInt("duration_minutes"), rs.getBigDecimal("price_eur"))
        );
    }

    public List<EmployeeDto> employees(Long serviceId) {
        if (serviceId == null) {
            return jdbc.query(
                "SELECT id, display_name FROM employees WHERE active = TRUE ORDER BY display_name, id",
                (rs, row) -> new EmployeeDto(rs.getLong("id"), rs.getString("display_name"))
            );
        }
        return jdbc.query(
            "SELECT e.id, e.display_name FROM employees e " +
            "JOIN employee_services es ON es.employee_id = e.id " +
            "JOIN services s ON s.id = es.service_id " +
            "WHERE e.active = TRUE AND s.active = TRUE AND s.id = ? ORDER BY e.display_name, e.id",
            (rs, row) -> new EmployeeDto(rs.getLong("id"), rs.getString("display_name")),
            serviceId
        );
    }

    public List<SlotResponse> availableSlots(long employeeId, long serviceId, LocalDate date) {
        return availableSlots(employeeId, serviceId, date, null);
    }

    List<SlotResponse> availableSlots(long employeeId, long serviceId, LocalDate date, Long excludedId) {
        if (date.isBefore(LocalDate.now(clock.withZone(zone)))) {
            return List.of();
        }

        int duration = requireDuration(employeeId, serviceId);
        Hours hours = workingHours(employeeId, date);
        if (hours == null) {
            return List.of();
        }

        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();

        List<Interval> occupied = jdbc.query(
            "SELECT starts_at, ends_at FROM appointments " +
            "WHERE employee_id = ? AND status IN ('PENDING','CONFIRMED') " +
            "AND starts_at < ? AND ends_at > ? AND id IS DISTINCT FROM ?",
            (rs, i) -> new Interval(
                rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant()),
            employeeId, Timestamp.from(dayEnd), Timestamp.from(dayStart), excludedId
        );

        // Absences block slots even when no appointment has been entered.
        occupied.addAll(jdbc.query(
            "SELECT starts_at, ends_at FROM employee_absences " +
            "WHERE employee_id = ? AND starts_at < ? AND ends_at > ?",
            (rs, i) -> new Interval(
                rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant()),
            employeeId, Timestamp.from(dayEnd), Timestamp.from(dayStart)
        ));

        List<SlotResponse> slots = new ArrayList<>();
        for (int minute = hours.start().toSecondOfDay() / 60;
             minute + duration <= hours.end().toSecondOfDay() / 60;
             minute += slotInterval) {
            LocalTime time = LocalTime.ofSecondOfDay(minute * 60);
            ZonedDateTime localStart = date.atTime(time).atZone(zone);
            // Do not return imaginary local times across a daylight-saving gap.
            if (!localStart.toLocalTime().equals(time)) {
                continue;
            }
            Instant start = localStart.toInstant();
            Instant end = start.plus(duration, ChronoUnit.MINUTES);
            if (start.isBefore(clock.instant())) {
                continue;
            }
            if (!end.atZone(zone).toLocalDate().equals(date) ||
                end.atZone(zone).toLocalTime().isAfter(hours.end())) {
                continue;
            }
            if (occupied.stream().anyMatch(interval ->
                    interval.start().isBefore(end) && interval.end().isAfter(start))) {
                continue;
            }
            slots.add(new SlotResponse(localStart.toOffsetDateTime(), end.atZone(zone).toOffsetDateTime()));
        }
        return slots;
    }

    @Transactional
    public BookingResponse book(BookingRequest request) {
        lockEmployee(request.employeeId());
        Instant start = request.startsAt().toInstant();
        Instant end = validateSlot(request.employeeId(), request.serviceId(), start, null);
        String token = BookingToken.generate();
        Instant expiresAt = BookingToken.earlier(start, clock.instant().plus(7, ChronoUnit.DAYS));
        try {
            Long id = jdbc.queryForObject(
                """
                INSERT INTO appointments (employee_id, service_id, customer_name, customer_email,
                    customer_phone, starts_at, ends_at, status, manage_token_hash, manage_token_expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, ?) RETURNING id
                """,
                Long.class, request.employeeId(), request.serviceId(), request.customerName().trim(),
                request.customerEmail().trim(), request.customerPhone(), Timestamp.from(start),
                Timestamp.from(end), BookingToken.hash(token), Timestamp.from(expiresAt)
            );
            return new BookingResponse(id, request.employeeId(), request.serviceId(),
                                       start, end, "CONFIRMED", token, expiresAt);
        } catch (DataAccessException ex) {
            throw bookingWriteError(ex);
        }
    }

    void lockEmployee(long employeeId) {
        // Serialise reservations for the same employee, even across distinct time slots.
        Boolean active = jdbc.query(
            "SELECT active FROM employees WHERE id = ? FOR UPDATE",
            rs -> rs.next() ? rs.getBoolean("active") : null,
            employeeId
        );
        if (active == null || !active) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.djelatnik_nije_dostupan");
        }
    }

    Instant validateSlot(long employeeId, long serviceId, Instant start, Long excludedId) {
        int duration = requireDuration(employeeId, serviceId);
        Instant end = start.plus(duration, ChronoUnit.MINUTES);
        if (!start.isAfter(clock.instant())) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.termin_mora_biti_u_buducnosti");
        }

        ZonedDateTime localStart = start.atZone(zone);
        ZonedDateTime localEnd = end.atZone(zone);
        if (!localStart.toLocalDate().equals(localEnd.toLocalDate())) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.termin_mora_zavrsiti_isti_dan");
        }
        Hours hours = workingHours(employeeId, localStart.toLocalDate());
        if (hours == null || localStart.toLocalTime().isBefore(hours.start()) ||
                localEnd.toLocalTime().isAfter(hours.end()) ||
                localStart.toLocalTime().getSecond() != 0 ||
                localStart.toLocalTime().getNano() != 0 ||
                (localStart.toLocalTime().toSecondOfDay() / 60 -
                 hours.start().toSecondOfDay() / 60) % slotInterval != 0) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.termin_je_izvan_radnog_vremena");
        }

        Integer absences = jdbc.queryForObject(
            "SELECT COUNT(*) FROM employee_absences " +
            "WHERE employee_id = ? AND starts_at < ? AND ends_at > ?",
            Integer.class, employeeId, Timestamp.from(end), Timestamp.from(start)
        );
        if (absences != null && absences > 0) {
            throw new BookingException(HttpStatus.CONFLICT, "error.djelatnik_je_odsutan_u_odabranom_terminu");
        }

        Integer overlapping = jdbc.queryForObject(
            "SELECT COUNT(*) FROM appointments WHERE employee_id = ? " +
            "AND status IN ('PENDING','CONFIRMED') AND starts_at < ? AND ends_at > ? AND id IS DISTINCT FROM ?",
            Integer.class, employeeId, Timestamp.from(end), Timestamp.from(start), excludedId
        );
        if (overlapping != null && overlapping > 0) {
            throw new BookingException(HttpStatus.CONFLICT, "error.odabrani_termin_je_zauzet");
        }

        return end;
    }

    RuntimeException bookingWriteError(DataAccessException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof java.sql.SQLException sql && "23P01".equals(sql.getSQLState())) {
                return new BookingException(HttpStatus.CONFLICT, "error.odabrani_termin_je_zauzet");
            }
            cause = cause.getCause();
        }
        return ex;
    }

    private int requireDuration(long employeeId, long serviceId) {
        List<Integer> durations = jdbc.query(
            "SELECT s.duration_minutes FROM services s " +
            "JOIN employee_services es ON es.service_id = s.id " +
            "JOIN employees e ON e.id = es.employee_id " +
            "WHERE s.id = ? AND e.id = ? AND s.active = TRUE AND e.active = TRUE",
            (rs, row) -> rs.getInt(1), serviceId, employeeId
        );
        if (durations.isEmpty()) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.usluga_nije_dostupna_kod_odabranog_djelatnika");
        }
        return durations.get(0);
    }

    private Hours workingHours(long employeeId, LocalDate date) {
        List<Hours> hours = jdbc.query(
            "SELECT start_time, end_time FROM working_hours WHERE employee_id = ? AND iso_day = ?",
            (rs, row) -> new Hours(rs.getTime("start_time").toLocalTime(),
                                   rs.getTime("end_time").toLocalTime()),
            employeeId, date.getDayOfWeek().getValue()
        );
        return hours.isEmpty() ? null : hours.get(0);
    }

    private record Hours(LocalTime start, LocalTime end) {}
    private record Interval(Instant start, Instant end) {}

    public record ServiceDto(Long id, String name, String description, int durationMinutes,
                             java.math.BigDecimal priceEur) {}
    public record EmployeeDto(Long id, String displayName) {}
}
