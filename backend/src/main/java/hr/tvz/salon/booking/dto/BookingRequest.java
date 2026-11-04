package hr.tvz.salon.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public record BookingRequest(
        @NotNull @Positive Long employeeId,
        @NotNull @Positive Long serviceId,
        @NotBlank @Size(max = 160) String customerName,
        @NotBlank @Email @Size(max = 254) String customerEmail,
        @Size(max = 40) String customerPhone,
        @NotNull OffsetDateTime startsAt
) {}
