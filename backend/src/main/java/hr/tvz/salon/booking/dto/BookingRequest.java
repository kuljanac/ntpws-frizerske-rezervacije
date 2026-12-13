package hr.tvz.salon.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * Tijelo zahtjeva {@code POST /api/bookings}. Ograničenja (Bean Validation) provjeravaju se zbog
 * {@code @Valid} u {@code BookingController}; neispravan ulaz daje 400. Isti oblik opisuje
 * {@code docs/schemas/booking-request.schema.json}. Telefon je jedino neobavezno polje.
 */
public record BookingRequest(
        @NotNull @Positive Long employeeId,
        @NotNull @Positive Long serviceId,
        @NotBlank @Size(max = 160) String customerName,
        @NotBlank @Email @Size(max = 254) String customerEmail,
        @Size(max = 40) String customerPhone,
        @NotNull OffsetDateTime startsAt
) {}
