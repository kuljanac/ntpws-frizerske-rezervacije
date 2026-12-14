package hr.tvz.salon.booking.dto;

import java.time.Instant;

/**
 * Odgovor nakon uspješne rezervacije (201). {@code manageToken} je jedini trenutak kad klijent vidi
 * token u čitljivom obliku; poslužitelj ga kasnije ne može ponovno prikazati jer čuva samo sažetak.
 * Vremena su {@link Instant}, pa se u JSON-u zapisuju u UTC-u.
 */
public record BookingResponse(
        Long id,
        Long employeeId,
        Long serviceId,
        Instant startsAt,
        Instant endsAt,
        String status,
        String manageToken,
        Instant manageTokenExpiresAt
) {
    public BookingResponse(Long id, Long employeeId, Long serviceId,
                           Instant startsAt, Instant endsAt, String status) {
        this(id, employeeId, serviceId, startsAt, endsAt, status, null, null);
    }
}
