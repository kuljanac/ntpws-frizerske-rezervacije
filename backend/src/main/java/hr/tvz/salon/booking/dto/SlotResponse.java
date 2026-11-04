package hr.tvz.salon.booking.dto;

import java.time.OffsetDateTime;

public record SlotResponse(OffsetDateTime startsAt, OffsetDateTime endsAt) {}
