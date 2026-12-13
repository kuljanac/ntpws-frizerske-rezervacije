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

/**
 * Poslovna logika rezervacija: popis aktivnih usluga i frizera, izračun slobodnih termina, provjera
 * termina i upis rezervacije u transakciji. Tok zahtjeva: {@link BookingController} (ili
 * {@link BookingManagementService} za promjenu termina) → ovaj servis → PostgreSQL preko
 * {@link JdbcTemplate} s vezanim parametrima.
 *
 * <p>Vremena se u bazi čuvaju kao {@code timestamptz} (trenutak u vremenu), a dan, radno vrijeme i
 * termini računaju se u vremenskoj zoni salona ({@code salon.time-zone}, zadano Europe/Zagreb).
 * Termini se nude u koracima od {@code salon.slot-interval-minutes} (zadano 15) minuta od početka
 * radnog vremena.
 */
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

    /**
     * Izračun slobodnih termina za frizera, uslugu i datum.
     * <ol>
     *   <li>Prošli datum ili dan kad frizer ne radi daju prazan popis; usluga koju frizer ne radi daje 404.</li>
     *   <li>Zauzeto je sve što se preklapa s aktivnim rezervacijama (PENDING, CONFIRMED) i odsutnostima
     *       frizera tog dana. {@code excludedId} izostavlja rezervaciju koja se upravo premješta, da ne
     *       blokira sama sebe; za novu rezervaciju je {@code null}.</li>
     *   <li>Kandidati kreću od početka radnog vremena u koracima od {@code slotInterval} minuta, dok
     *       cijela usluga stane do kraja radnog vremena.</li>
     *   <li>Preskaču se: lokalna vremena koja ne postoje zbog prelaska na ljetno vrijeme, termini čiji je
     *       početak već prošao, termini koji bi završili sljedeći dan ili nakon kraja radnog vremena te
     *       termini koji se preklapaju sa zauzetim intervalom.</li>
     * </ol>
     * Preklapanje se gleda kao poluotvoreni interval [početak, kraj): 10:00–10:30 ne smeta terminu
     * 10:30–11:00, isto kao exclusion constraint u bazi.
     */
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

        // "id IS DISTINCT FROM ?" radi i kad je excludedId null (tada se ne izostavlja nijedan redak),
        // za razliku od "id <> ?", koji bi s null vrijednošću odbacio sve retke.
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

    /**
     * Upis nove rezervacije u jednoj transakciji ({@code @Transactional}):
     * <ol>
     *   <li>zaključava redak frizera ({@link #lockEmployee}), pa se rezervacije istog frizera obrađuju
     *       jedna za drugom;</li>
     *   <li>ponovno provjerava termin na poslužitelju ({@link #validateSlot}), neovisno o tome što je
     *       preglednik prikazao;</li>
     *   <li>generira privatni token za upravljanje ({@link BookingToken}); u bazu ide samo njegov SHA-256
     *       sažetak, a poveznica vrijedi do početka termina, najdulje 7 dana od rezervacije;</li>
     *   <li>sprema rezervaciju sa statusom CONFIRMED. Okidač u bazi u istoj transakciji stavlja je u red
     *       {@code google_calendar_queue}.</li>
     * </ol>
     * Ako se ipak pojavi preklapanje, exclusion constraint u bazi odbija upis, a
     * {@link #bookingWriteError} to pretvara u 409. Token se u čitljivom obliku vraća samo u ovom odgovoru.
     */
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

    /**
     * {@code SELECT ... FOR UPDATE} nad retkom frizera drži zaključavanje do kraja transakcije. Isti redak
     * zaključavaju nova rezervacija, promjena termina i unos odsutnosti ({@code AdminAbsenceController}),
     * pa se njihove provjere i upisi za istog frizera ne mogu ispreplesti. Druga transakcija čeka dok
     * prva ne završi. Neaktivan ili nepostojeći frizer daje 404.
     */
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

    /**
     * Provjera termina na poslužitelju prije upisa ili promjene; vraća kraj termina. Inače baca
     * {@link BookingException}: 404 ako frizer ne radi tu uslugu; 400 ako termin nije u budućnosti,
     * ne završava isti dan, izlazi iz radnog vremena ili ne počinje u koraku od {@code slotInterval}
     * minuta od početka radnog vremena; 409 ako je frizer odsutan ili se termin preklapa s aktivnom
     * rezervacijom. {@code excludedId} izostavlja rezervaciju koja se premješta.
     */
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

    /**
     * Prevodi pogrešku upisa. SQLSTATE 23P01 (exclusion_violation) znači da je constraint
     * {@code no_overlapping_active_appointments} odbio preklapajući termin istog frizera, pa klijent
     * dobiva 409. Uzrok se traži kroz cijeli lanac iznimki jer ga Spring omata u {@link DataAccessException}.
     * Ostale pogreške baze idu dalje i završavaju kao 500.
     */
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

    /** Trajanje usluge u minutama, ali samo ako je usluga aktivna i dodijeljena aktivnom frizeru; inače 404. */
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

    /** Radno vrijeme frizera za dan u tjednu (ISO: 1 = ponedjeljak, 7 = nedjelja) ili null ako taj dan ne radi. */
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

    // JSON oblici javnog kataloga: GET /api/services i GET /api/employees.
    public record ServiceDto(Long id, String name, String description, int durationMinutes,
                             java.math.BigDecimal priceEur) {}
    public record EmployeeDto(Long id, String displayName) {}
}
