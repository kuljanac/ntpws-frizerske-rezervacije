package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.SlotResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Upravljanje rezervacijom bez korisničkog računa, putem privatnog tokena iz poveznice koju je klijent
 * dobio nakon rezervacije. Token stiže u JSON tijelu ({@link BookingManagementController}); servis ga
 * hashira SHA-256 algoritmom i traži rezervaciju po sažetku, pa se sam token nigdje ne sprema.
 * Za provjeru termina i zaključavanje koristi iste metode kao nova rezervacija ({@link BookingService}).
 */
@Service
class BookingManagementService {
    private static final String FIND = """
        SELECT a.id, a.employee_id, a.service_id, e.display_name, s.name,
               a.starts_at, a.ends_at, a.status, a.manage_token_expires_at
        FROM appointments a
        JOIN employees e ON a.employee_id = e.id
        JOIN services s ON a.service_id = s.id
        WHERE a.manage_token_hash = ?
        """;

    private final JdbcTemplate jdbc;
    private final BookingService bookings;
    private final Clock clock;

    BookingManagementService(JdbcTemplate jdbc, BookingService bookings, Clock clock) {
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.clock = clock;
    }

    public ManagedBooking get(String token) {
        return find(BookingToken.hash(token), false);
    }

    /** Slobodni termini istog frizera i usluge; vlastita rezervacija ne blokira termine (excludedId). */
    public List<SlotResponse> availableSlots(String token, LocalDate date) {
        ManagedBooking booking = get(token);
        return bookings.availableSlots(booking.employeeId(), booking.serviceId(), date, booking.id());
    }

    /**
     * Promjena termina u jednoj transakciji. Redoslijed zaključavanja isti je kao kod nove rezervacije:
     * prvo redak frizera, zatim redak rezervacije ({@code FOR UPDATE OF a}). Kad sve transakcije
     * zaključavaju istim redom, ne mogu čekati jedna drugu u krug (deadlock). Isti početak ne mijenja
     * ništa. Novi termin prolazi istu provjeru kao nova rezervacija, a rok poveznice skraćuje se na novi
     * početak ako je on raniji ({@code LEAST}). Izmjena {@code starts_at} i {@code ends_at} preko okidača
     * ponovno stavlja rezervaciju u red za Google Calendar.
     */
    @Transactional
    public ManagedBooking reschedule(String token, Instant start) {
        byte[] hash = BookingToken.hash(token);
        ManagedBooking before = find(hash, false);
        // Follow the same lock order as new bookings before locking the appointment.
        bookings.lockEmployee(before.employeeId());
        ManagedBooking booking = find(hash, true);
        if (booking.startsAt().equals(start)) {
            return booking;
        }
        Instant end = bookings.validateSlot(booking.employeeId(), booking.serviceId(), start, booking.id());
        try {
            jdbc.update("""
                UPDATE appointments SET starts_at = ?, ends_at = ?,
                    manage_token_expires_at = LEAST(manage_token_expires_at, ?)
                WHERE id = ?
                """, Timestamp.from(start), Timestamp.from(end), Timestamp.from(start), booking.id());
        } catch (DataAccessException ex) {
            throw bookings.bookingWriteError(ex);
        }
        return find(hash, false);
    }

    /**
     * Otkazivanje: status prelazi u CANCELLED. Nakon toga {@link #find} za isti token vraća 410, pa
     * poveznica prestaje vrijediti. Okidač stavlja rezervaciju u red, a radnik briše događaj iz Google Calendara.
     */
    @Transactional
    public void cancel(String token) {
        ManagedBooking booking = find(BookingToken.hash(token), true);
        jdbc.update("UPDATE appointments SET status = 'CANCELLED' WHERE id = ?", booking.id());
    }

    /**
     * Traži rezervaciju po SHA-256 sažetku tokena. S {@code lock = true} dodaje {@code FOR UPDATE OF a},
     * što zaključava samo redak rezervacije, a ne i spojene retke frizera i usluge. Nepoznat token daje
     * 404, a istekla poveznica ili rezervacija koja više nije aktivna 410. Rok poveznice je raniji od
     * spremljenog roka i početka termina, pa poveznica nikad ne vrijedi nakon što termin počne.
     */
    private ManagedBooking find(byte[] hash, boolean lock) {
        List<ManagedBooking> result = jdbc.query(FIND + (lock ? " FOR UPDATE OF a" : ""), (rs, row) -> {
            Instant start = rs.getTimestamp("starts_at").toInstant();
            Instant expiry = rs.getTimestamp("manage_token_expires_at").toInstant();
            return new ManagedBooking(rs.getLong("id"), rs.getLong("employee_id"), rs.getLong("service_id"),
                rs.getString("display_name"), rs.getString("name"), start, rs.getTimestamp("ends_at").toInstant(),
                rs.getString("status"), BookingToken.earlier(start, expiry));
        }, hash);
        if (result.isEmpty()) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.poveznica_za_rezervaciju_nije_valjana");
        }
        ManagedBooking booking = result.get(0);
        if (!booking.expiresAt().isAfter(clock.instant())
                || !List.of("PENDING", "CONFIRMED").contains(booking.status())) {
            throw new BookingException(HttpStatus.GONE, "error.poveznica_je_istekla_ili_rezervacija_vise_nije_aktivna");
        }
        return booking;
    }

    /** Rezervacija kakvu vidi vlasnik poveznice: bez imena, e-maila i telefona klijenta. */
    record ManagedBooking(long id, long employeeId, long serviceId, String employeeName, String serviceName,
                          Instant startsAt, Instant endsAt, String status, Instant expiresAt) {}
}
