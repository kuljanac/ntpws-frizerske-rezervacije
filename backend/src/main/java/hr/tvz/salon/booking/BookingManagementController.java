package hr.tvz.salon.booking;

import hr.tvz.salon.booking.BookingManagementService.ManagedBooking;
import hr.tvz.salon.booking.dto.SlotResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API za upravljanje rezervacijom privatnom poveznicom: dohvat, slobodni termini, promjena termina
 * i otkazivanje. Svi zahtjevi su POST s tokenom u JSON tijelu, a ne u URL-u, pa se token ne pojavljuje
 * u adresama koje bilježe poslužitelji i preglednici. Format tokena (43 znaka, {@link BookingToken#FORMAT})
 * provjerava se prije poziva servisa, a neispravan daje 400. Rute su javne i izuzete od CSRF provjere
 * jer ne koriste kolačić sesije (vidi {@code SecurityConfig}). Logika je u {@link BookingManagementService}.
 */
@RestController
@RequestMapping(path = "/api/bookings/manage", consumes = MediaType.APPLICATION_JSON_VALUE)
class BookingManagementController {
    private final BookingManagementService management;

    BookingManagementController(BookingManagementService management) {
        this.management = management;
    }

    @PostMapping
    public ManagedBooking get(@Valid @RequestBody TokenRequest input) {
        return management.get(input.token());
    }

    @PostMapping("/availability")
    public List<SlotResponse> availability(@Valid @RequestBody AvailabilityRequest input) {
        return management.availableSlots(input.token(), input.date());
    }

    @PostMapping("/reschedule")
    public ManagedBooking reschedule(@Valid @RequestBody RescheduleRequest input) {
        return management.reschedule(input.token(), input.startsAt().toInstant());
    }

    @PostMapping("/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@Valid @RequestBody TokenRequest input) {
        management.cancel(input.token());
    }

    // Tijela zahtjeva; @Pattern odbija token koji nema točno 43 dopuštena znaka prije bilo kakvog upita u bazu.
    record TokenRequest(@NotNull @Pattern(regexp = BookingToken.FORMAT) String token) {}
    record AvailabilityRequest(@NotNull @Pattern(regexp = BookingToken.FORMAT) String token,
                               @NotNull LocalDate date) {}
    record RescheduleRequest(@NotNull @Pattern(regexp = BookingToken.FORMAT) String token,
                             @NotNull OffsetDateTime startsAt) {}
}
