package hr.tvz.salon.booking.dto;

import java.time.Instant;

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
