package hr.tvz.salon.booking.dto;

import java.time.OffsetDateTime;

/** Jedan slobodan termin: početak i kraj s pomakom vremenske zone salona (npr. {@code +01:00}). */
public record SlotResponse(OffsetDateTime startsAt, OffsetDateTime endsAt) {}
